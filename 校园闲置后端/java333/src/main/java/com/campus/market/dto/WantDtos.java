package com.campus.market.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class WantDtos {
    private WantDtos() {}

    public record Create(@NotBlank @Size(max = 100) String title,
                         @NotBlank @Size(min = 2, max = 60) String keyword,
                         @NotNull Long categoryId,
                         @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal budget,
                         @Size(max = 500) String detail) {}
    public record Offer(@NotNull Long productId, @Size(max = 500) String message) {}
    public record Seen(@NotNull @Min(0) Long throughProductId) {}

    public record Post(long id, String title, String keyword, String detail, long categoryId, String category,
                       BigDecimal budget, String status, String school, String campus, String requester,
                       boolean mine, long offers, boolean newMatches, LocalDateTime createdAt) {}
    public record Feed(List<Post> posts, boolean hasMore) {}
    public record Match(long id, String title, BigDecimal price, String condition, String image,
                        String place, boolean isNew) {}
    public record OfferResult(long conversationId) {}
}
