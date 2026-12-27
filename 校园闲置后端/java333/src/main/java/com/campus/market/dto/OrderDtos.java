package com.campus.market.dto;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {}
    public record Create(@NotEmpty @Size(max=100) List<@NotNull Long> cartItemIds,
                         @Pattern(regexp="^$|^1\\d{10}$", message="手机号格式不正确") String contactPhone,
                         @Size(max=200) String tradeLocation, @Size(max=500) String buyerRemark) {}
    public record Refund(@NotBlank @Size(max=500) String reason) {}
    public record Item(Long productId, String productTitle, String productImage, BigDecimal unitPrice,
                       Integer quantity, BigDecimal subtotal, String conditionLevel, String school,
                       String campus, String tradeLocation, String sellerName) {}
    public record View(Long id, String orderNo, Long buyerId, Long sellerId, BigDecimal totalAmount,
                       String status, String contactPhone, String tradeLocation, String buyerRemark,
                       LocalDateTime createdAt, List<Item> items, String buyerName, LocalDateTime completedAt,
                       String refundReason, BigDecimal refundAmount, LocalDateTime refundedAt,
                       LocalDateTime remindedAt, LocalDateTime pickupTime, String confirmedPickupLocation) {}
}
