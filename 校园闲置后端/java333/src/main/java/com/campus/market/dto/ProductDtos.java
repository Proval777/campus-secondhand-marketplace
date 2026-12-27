package com.campus.market.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ProductDtos {
    private ProductDtos() {}
    public record Save(@NotNull Long categoryId, @NotBlank @Size(max=100) String title,
                       @NotBlank @Size(max=5000) String description,
                       @NotNull @DecimalMin("0.01") @Digits(integer=8, fraction=2) BigDecimal price,
                       @DecimalMin("0") @Digits(integer=8, fraction=2) BigDecimal originalPrice,
                       @NotBlank @Size(max=20) String conditionLevel,
                       @Size(max=100) String campus, @Size(max=200) String tradeLocation,
                       @NotNull @Min(1) @Max(100000) Integer stock,
                       @NotEmpty @Size(max=6) List<@NotBlank @Size(max=500) String> imageUrls,
                       @Size(max=400) String defects, @Size(max=400) String accessories) {}
    public record Status(@NotBlank @Pattern(regexp="ON_SALE|OFF_SHELF") String status) {}
    public record View(Long id, Long sellerId, Long categoryId, String title, String description,
                       BigDecimal price, BigDecimal originalPrice, String conditionLevel, String campus,
                       String tradeLocation, String status, Integer stock, Integer viewCount, Integer soldCount,
                       List<String> imageUrls, LocalDateTime createdAt, String school, String seller,
                       String category, Long likes, String defects, String accessories) {}
}
