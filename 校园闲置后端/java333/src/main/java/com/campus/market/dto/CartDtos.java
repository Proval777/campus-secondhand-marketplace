package com.campus.market.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class CartDtos {
    private CartDtos() {}
    public record Add(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record Update(@NotNull @Min(1) Integer quantity, Boolean selected) {}
    public record View(Long id, Long productId, String title, BigDecimal price, Integer stock,
                       String status, Integer quantity, Boolean selected, String imageUrl,
                       String conditionLevel, String school, String campus, String tradeLocation, Long sellerId) {}
}
