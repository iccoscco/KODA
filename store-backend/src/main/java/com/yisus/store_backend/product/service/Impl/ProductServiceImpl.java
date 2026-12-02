package com.yisus.store_backend.product.service.Impl;

import com.yisus.store_backend.category.model.Category;
import com.yisus.store_backend.category.repository.CategoryRepository;
import com.yisus.store_backend.product.dto.ProductCreateDTO;
import com.yisus.store_backend.product.dto.ProductDTO;
import com.yisus.store_backend.product.dto.ProductImageDTO;
import com.yisus.store_backend.product.dto.ProductUpdateDTO;
import com.yisus.store_backend.product.model.Product;
import com.yisus.store_backend.product.model.ProductImage;
import com.yisus.store_backend.product.model.StockMovement.MovementType;
import com.yisus.store_backend.product.repository.ProductImageRepository;
import com.yisus.store_backend.product.repository.ProductRepository;
import com.yisus.store_backend.product.service.ProductService;
import com.yisus.store_backend.product.service.StockMovementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductServiceImpl implements ProductService {
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductImageRepository productImageRepository;
    private final StockMovementService stockMovementService;
    private final com.yisus.store_backend.sede.context.SedeContext sedeContext;

    @Override
    @Transactional
    public ProductDTO createProduct(ProductCreateDTO request) {
        // Bug #6 fix: validar que el descuento esté entre 0 y 100 ANTES de guardar
        if (request.getDiscountPercentage() != null) {
            validateDiscountPercentage(request.getDiscountPercentage());
        }

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new RuntimeException("Category not found"));

        // Si ya existe un producto con ese nombre, decidir según su estado:
        // - Activo  -> duplicado real, rechazar.
        // - Inactivo (soft-deleted) -> reactivar con los nuevos datos para evitar
        //   chocar con la restricción UNIQUE en la columna name.
        var existingOpt = productRepository.findByName(request.getName());
        if (existingOpt.isPresent()) {
            Product existing = existingOpt.get();
            if (Boolean.TRUE.equals(existing.getIsActive())) {
                throw new DuplicateKeyException("Product already exists");
            }
            validateSkuAvailable(request.getSku(), existing.getId());

            existing.setPurchasePrice(request.getPurchasePrice());
            existing.setSalePrice(request.getSalePrice());
            existing.setDiscountPercentage(request.getDiscountPercentage());
            existing.setDiscountStart(request.getDiscountStart());
            existing.setDiscountEnd(request.getDiscountEnd());
            existing.setIsFeatured(request.getIsFeatured());
            existing.setTotalSold(0L);
            existing.setCategory(category);
            existing.setMinStock(request.getMinStock());
            existing.setSku(normalizeSku(request.getSku()));
            existing.setStock(request.getStock() != null ? request.getStock() : 0);
            existing.setIsActive(true);

            Product reactivated = productRepository.save(existing);
            productRepository.flush();
            if (reactivated.getStock() > 0) {
                stockMovementService.registerMovement(reactivated, reactivated.getStock(), MovementType.INPUT, "MANUAL_ADD");
            }
            log.info("Product '{}' reactivated and updated successfully", reactivated.getName());
            return convertToDTO(reactivated);
        }

        validateSkuAvailable(request.getSku(), null);

        Product product = Product.builder()
                .sede(sedeContext.requireSede())
                .name(request.getName())
                .purchasePrice(request.getPurchasePrice())
                .salePrice(request.getSalePrice())
                .discountPercentage(request.getDiscountPercentage())
                .discountStart(request.getDiscountStart())
                .discountEnd(request.getDiscountEnd())
                .isFeatured(request.getIsFeatured())
                .totalSold(0L)
                .category(category)
                .minStock(request.getMinStock())
                .stock(request.getStock() != null ? request.getStock() : 0)
                .sku(normalizeSku(request.getSku()))
                .isActive(true)
                .build();

        Product savedProduct = productRepository.save(product);
        productRepository.flush();
        if (savedProduct.getStock() > 0) {
            stockMovementService.registerMovement(savedProduct, savedProduct.getStock(), MovementType.INPUT, "MANUAL_ADD");
        }
        log.info("Product '{}' created successfully", savedProduct.getName());

        return convertToDTO(savedProduct);
    }

    // Bug #6 fix: método de validación de porcentaje de descuento
    private void validateDiscountPercentage(java.math.BigDecimal discount) {
        if (discount.compareTo(java.math.BigDecimal.ZERO) < 0
                || discount.compareTo(java.math.BigDecimal.valueOf(100)) > 0) {
            throw new RuntimeException("Discount percentage must be between 0 and 100");
        }
    }

    private String normalizeSku(String sku) {
        return (sku == null || sku.isBlank()) ? null : sku.trim();
    }

    /** Valida que el SKU (único) no esté en uso por otro producto. */
    private void validateSkuAvailable(String sku, Long currentProductId) {
        String normalized = normalizeSku(sku);
        if (normalized == null) return;
        productRepository.findBySku(normalized).ifPresent(other -> {
            if (!other.getId().equals(currentProductId)) {
                throw new DuplicateKeyException("SKU already exists");
            }
        });
    }

    @Override
    @Transactional
    public ProductDTO updateProduct(Long id, ProductUpdateDTO productUpdateDTO) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        if (productUpdateDTO.getName() != null) {
            productRepository.findByName(productUpdateDTO.getName())
                    .ifPresent(existing -> {
                        if (!existing.getId().equals(id)) {
                            throw new DuplicateKeyException("Product already exists");
                        }
                    });
            product.setName(productUpdateDTO.getName());
        }

        if (productUpdateDTO.getPurchasePrice() != null) {
            product.setPurchasePrice(productUpdateDTO.getPurchasePrice());
        }
        if (productUpdateDTO.getSalePrice() != null) {
            product.setSalePrice(productUpdateDTO.getSalePrice());
        }
        if (productUpdateDTO.getDiscountPercentage() != null) {
            validateDiscountPercentage(productUpdateDTO.getDiscountPercentage());
            product.setDiscountPercentage(productUpdateDTO.getDiscountPercentage());
        }
        if (productUpdateDTO.getDiscountStart() != null) {
            product.setDiscountStart(productUpdateDTO.getDiscountStart());
        }
        if (productUpdateDTO.getDiscountEnd() != null) {
            product.setDiscountEnd(productUpdateDTO.getDiscountEnd());
        }
        if (productUpdateDTO.getIsFeatured() != null) {
            product.setIsFeatured(productUpdateDTO.getIsFeatured());
        }
        if (productUpdateDTO.getCategoryId() != null) {
            Category category = categoryRepository.findById(productUpdateDTO.getCategoryId())
                    .orElseThrow(() -> new RuntimeException("Category not found"));
            product.setCategory(category);
        }
        if (productUpdateDTO.getMinStock() != null) {
            product.setMinStock(productUpdateDTO.getMinStock());
        }
        if (productUpdateDTO.getSku() != null) {
            validateSkuAvailable(productUpdateDTO.getSku(), id);
            product.setSku(normalizeSku(productUpdateDTO.getSku()));
        }
        if (productUpdateDTO.getStock() != null) {
            applyStockChange(product, productUpdateDTO.getStock());
        }
        productRepository.save(product);
        productRepository.flush();

        Product refreshed = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        return convertToDTO(refreshed);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        // Liberar el SKU (columna UNIQUE) para que pueda reutilizarse más tarde,
        // conservándolo como histórico con un prefijo.
        String currentSku = product.getSku();
        if (currentSku != null && !currentSku.isBlank() && !currentSku.startsWith("DEL_")) {
            product.setSku("DEL_" + System.currentTimeMillis() + "_" + product.getId() + "_" + currentSku);
        }

        product.setIsActive(false);
        productRepository.save(product);
        log.info("Product '{}' deleted (deactivated) successfully", product.getName());
    }

    @Override
    @Transactional
    public void updateProductStatus(Long id, Boolean productUpdateStatusDTO) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        product.setIsActive(productUpdateStatusDTO);
        productRepository.save(product);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDTO getProductById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        return convertToDTO(product);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> getAllProducts(String search) {
        if (search == null || search.trim().isEmpty()) {
            return productRepository.findAllByIsActiveTrue().stream()
                    .map(this::convertToDTO)
                    .toList();
        }
        return productRepository.findBySearch(search).stream().map(this::convertToDTO).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> getAllProductsPaginated(String search, Pageable pageable) {
        if (search == null || search.trim().isEmpty()) {
            return productRepository.findAllByIsActiveTrue(pageable).map(this::convertToDTO);
        } else {
            return productRepository.findBySearch(search, pageable).map(this::convertToDTO);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> getProductsByCategoryId(Long categoryId) {
        return productRepository.findAllByCategoryIdAndIsActiveTrue(categoryId).stream()
                .map(this::convertToDTO)
                .toList();
    }

    // ── Stock ────────────────────────────────────────────────────────────────

    /** Fija el stock y registra el movimiento correspondiente si cambió. */
    private void applyStockChange(Product product, int newStock) {
        if (newStock < 0) {
            throw new RuntimeException("Stock cannot be negative");
        }
        int oldStock = product.getStock() != null ? product.getStock() : 0;
        if (newStock != oldStock) {
            product.setStock(newStock);
            int diff = newStock - oldStock;
            MovementType type = diff > 0 ? MovementType.INPUT : MovementType.OUTPUT;
            stockMovementService.registerMovement(product, Math.abs(diff), type, "STOCK_UPDATE");
        }
    }

    @Override
    @Transactional
    public ProductDTO updateStock(Long id, Integer newStock) {
        if (newStock == null) {
            throw new RuntimeException("Stock is required");
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        applyStockChange(product, newStock);
        productRepository.saveAndFlush(product);
        return convertToDTO(product);
    }

    @Override
    @Transactional
    public ProductDTO addStock(Long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new RuntimeException("Quantity must be positive");
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        product.setStock(product.getStock() + quantity);
        stockMovementService.registerMovement(product, quantity, MovementType.INPUT, "MANUAL_ADD");
        productRepository.saveAndFlush(product);
        return convertToDTO(product);
    }

    @Override
    @Transactional
    public ProductDTO subtractStock(Long id, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new RuntimeException("Quantity must be positive");
        }
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found"));
        if (product.getStock() < quantity) {
            throw new RuntimeException("Insufficient stock");
        }
        product.setStock(product.getStock() - quantity);
        stockMovementService.registerMovement(product, quantity, MovementType.OUTPUT, "MANUAL_SUBTRACT");
        productRepository.saveAndFlush(product);
        return convertToDTO(product);
    }

    // ── Imágenes ─────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public ProductDTO uploadImages(Long productId, MultipartFile[] files) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new RuntimeException("Product not found"));

        if (files == null || files.length == 0) return convertToDTO(product);

        try {
            Path uploadDir = Paths.get("uploads", "products").toAbsolutePath().normalize();
            Files.createDirectories(uploadDir);

            for (int i = 0; i < files.length; i++) {
                MultipartFile file = files[i];
                if (file == null || file.isEmpty()) continue;

                if (!isImageFile(file)) {
                    throw new RuntimeException("Only image files are allowed");
                }

                String fileName = sanitizeFilename(file);
                Path filePath = uploadDir.resolve(fileName).normalize();

                if (!filePath.startsWith(uploadDir)) {
                    throw new RuntimeException("Invalid file path");
                }

                Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

                boolean hasPriorImages = !productImageRepository.findByProductIdOrderByIsMainDesc(productId).isEmpty();
                boolean isFirstImage = !hasPriorImages && i == 0;

                productImageRepository.save(ProductImage.builder()
                        .product(product)
                        .url("/uploads/products/" + fileName)
                        .isMain(isFirstImage)
                        .build());
            }
            productImageRepository.flush();

            return convertToDTO(product);
        } catch (Exception e) {
            throw new RuntimeException("Failed to upload images: " + e.getMessage(), e);
        }
    }

    private boolean isImageFile(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType != null && contentType.startsWith("image/");
    }

    private String sanitizeFilename(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.trim().isEmpty()) {
            throw new RuntimeException("Filename cannot be empty");
        }

        String justFilename = originalFilename
                .replaceAll(".*[/\\\\]", "")
                .replaceAll("[^a-zA-Z0-9._-]", "_");

        if (justFilename.isEmpty() || justFilename.contains("..")) {
            throw new RuntimeException("Invalid filename");
        }

        int lastDot = justFilename.lastIndexOf('.');
        String extension = lastDot >= 0 ? justFilename.substring(lastDot + 1).toLowerCase() : "";

        List<String> allowedExtensions = List.of("jpg", "jpeg", "png", "webp");
        if (!allowedExtensions.contains(extension)) {
            throw new RuntimeException("File type not allowed: " + extension);
        }

        String timestamp = java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String uuid = java.util.UUID.randomUUID().toString().substring(0, 8);

        return String.format("%s_%s.%s", timestamp, uuid, extension);
    }

    @Override
    @Transactional
    public void deleteProductImage(Long imageId) {
        ProductImage image = productImageRepository.findById(imageId)
                .orElseThrow(() -> new RuntimeException("Image not found"));

        try {
            String url = image.getUrl();
            if (url != null && url.startsWith("/uploads/")) {
                Files.deleteIfExists(Paths.get(url.substring(1)));
            }
        } catch (Exception e) {
            log.error("Failed to delete physical file for image: {}", imageId, e);
        }

        Long productId = image.getProduct().getId();
        boolean wasMain = Boolean.TRUE.equals(image.getIsMain());

        productImageRepository.delete(image);
        productImageRepository.flush();

        if (wasMain) {
            List<ProductImage> remaining = productImageRepository.findByProductIdOrderByIsMainDesc(productId);
            if (!remaining.isEmpty()) {
                ProductImage nextMain = remaining.getFirst();
                nextMain.setIsMain(true);
                productImageRepository.save(nextMain);
            }
        }
    }

    @Override
    @Transactional
    public ProductDTO setMainProductImage(Long imageId) {
        ProductImage chosen = productImageRepository.findById(imageId)
                .orElseThrow(() -> new RuntimeException("Image not found"));
        Product product = chosen.getProduct();
        List<ProductImage> all = productImageRepository.findByProductIdOrderByIsMainDesc(product.getId());
        for (ProductImage img : all) {
            boolean shouldBeMain = img.getId().equals(imageId);
            if (Boolean.TRUE.equals(img.getIsMain()) != shouldBeMain) {
                img.setIsMain(shouldBeMain);
            }
        }
        productImageRepository.saveAll(all);
        productImageRepository.flush();
        return convertToDTO(product);
    }

    // ── Conversión ───────────────────────────────────────────────────────────

    private ProductDTO convertToDTO(Product product) {
        List<ProductImageDTO> images = productImageRepository.findByProductIdOrderByIsMainDesc(product.getId())
                .stream()
                .map(image -> ProductImageDTO.builder()
                        .id(image.getId())
                        .productId(product.getId())
                        .url(image.getUrl())
                        .isMain(image.getIsMain())
                        .createdAt(image.getCreatedAt())
                        .build())
                .toList();

        return ProductDTO.builder()
                .id(product.getId())
                .name(product.getName())
                .purchasePrice(product.getPurchasePrice())
                .salePrice(product.getSalePrice())
                .discountPercentage(product.getDiscountPercentage())
                .discountStart(product.getDiscountStart())
                .discountEnd(product.getDiscountEnd())
                .isFeatured(product.getIsFeatured())
                .totalSold(product.getTotalSold())
                .categoryId(product.getCategory() != null ? product.getCategory().getId() : null)
                .categoryName(product.getCategory() != null ? product.getCategory().getName() : null)
                .minStock(product.getMinStock())
                .stock(product.getStock())
                .sku(product.getSku())
                .isActive(product.getIsActive())
                .createdAt(product.getCreatedAt())
                .updatedAt(product.getUpdatedAt())
                .images(images)
                .build();
    }
}
