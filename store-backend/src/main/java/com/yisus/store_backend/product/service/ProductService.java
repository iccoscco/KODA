package com.yisus.store_backend.product.service;

import com.yisus.store_backend.product.dto.ProductCreateDTO;
import com.yisus.store_backend.product.dto.ProductDTO;
import com.yisus.store_backend.product.dto.ProductUpdateDTO;
import com.yisus.store_backend.product.dto.ProductImageDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProductService {
    ProductDTO createProduct(ProductCreateDTO request);
    ProductDTO updateProduct(Long id, ProductUpdateDTO request);
    void deleteProduct(Long id);
    void updateProductStatus(Long id, Boolean isActive);
    ProductDTO getProductById(Long id);
    List<ProductDTO> getAllProducts(String search);
    Page<ProductDTO> getAllProductsPaginated(String search, Pageable pageable);
    List<ProductDTO> getProductsByCategoryId(Long categoryId);

    ProductDTO updateStock(Long id, Integer newStock);
    ProductDTO addStock(Long id, Integer quantity);
    ProductDTO subtractStock(Long id, Integer quantity);

    ProductDTO uploadImages(Long productId, MultipartFile[] files);
    void deleteProductImage(Long imageId);
    /** Marca una imagen como principal del producto; el resto pasa a no principal. */
    ProductDTO setMainProductImage(Long imageId);
}
