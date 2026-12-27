package com.campus.market.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class FavoriteDtos {
    private FavoriteDtos() {}

    public record View(Long productId, String title, BigDecimal price, String status,
                       String imageUrl, LocalDateTime createdAt) {}
}