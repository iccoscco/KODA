package com.yisus.store_backend.product.service.Impl;

import com.yisus.store_backend.product.dto.StockMovementDTO;
import com.yisus.store_backend.product.model.Product;
import com.yisus.store_backend.product.model.StockMovement;
import com.yisus.store_backend.product.model.StockMovement.MovementType;
import com.yisus.store_backend.product.repository.StockMovementRepository;
import com.yisus.store_backend.product.service.StockMovementService;
import com.yisus.store_backend.user.model.User;
import com.yisus.store_backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StockMovementServiceImpl implements StockMovementService {

    private final StockMovementRepository stockMovementRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public void registerMovement(Product product, Integer quantity, MovementType type, String reason) {
        if (quantity == null || quantity <= 0) {
            return;
        }

        BigDecimal unitCost = BigDecimal.ZERO;
        if (type == MovementType.INPUT) {
            unitCost = product.getPurchasePrice() != null ? product.getPurchasePrice() : BigDecimal.ZERO;
        } else {
            unitCost = product.getSalePrice() != null ? product.getSalePrice() : BigDecimal.ZERO;
        }
        
        BigDecimal total = unitCost.multiply(BigDecimal.valueOf(quantity));

        User currentUser = getCurrentUser();
        StockMovement movement = StockMovement.builder()
                .product(product)
                .quantity(quantity)
                .type(type)
                .reason(reason)
                .user(currentUser)
                .unitCost(unitCost)
                .total(total)
                .build();
        stockMovementRepository.save(movement);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockMovementDTO> getMovementsByProductId(Long productId) {
        List<StockMovement> movements = stockMovementRepository.findByProductIdOrderByCreatedAtDesc(productId);
        return movements.stream()
                .map(this::convertToDTO)
                .toList();
    }

    private StockMovementDTO convertToDTO(StockMovement movement) {
        return StockMovementDTO.builder()
                .id(movement.getId())
                .productId(movement.getProduct().getId())
                .quantity(movement.getQuantity())
                .type(movement.getType().name())
                .reason(movement.getReason())
                .userName(movement.getUser() != null ? movement.getUser().getName() : "Sistema")
                .unitCost(movement.getUnitCost())
                .total(movement.getTotal())
                .createdAt(movement.getCreatedAt())
                .build();
    }

    private User getCurrentUser() {
        try {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !auth.getName().equals("anonymousUser")) {
                return userRepository.findByEmail(auth.getName()).orElse(null);
            }
        } catch (Exception e) {
            // ignore
        }
        return null;
    }
}
