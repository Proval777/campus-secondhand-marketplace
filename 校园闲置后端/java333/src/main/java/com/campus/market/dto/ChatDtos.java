package com.campus.market.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ChatDtos {
    private ChatDtos() {}
    public record Open(@NotNull @Pattern(regexp="MERCHANT|SUPPORT") String kind, Long productId) {}
    public record Send(@NotBlank @Size(max=1000) String content, Long orderId) {}
    public record Ticket(@NotBlank @Size(max=1000) String reason) {}
    public record AppointmentCreate(@NotNull LocalDateTime proposedAt, @NotBlank @Size(max=200) String location,
                                    @Size(max=500) String note, Long orderId) {}
    public record AppointmentAction(@NotNull @Pattern(regexp="CONFIRMED|REJECTED|CANCELLED") String status) {}
    public record Appointment(Long id, Long conversationId, Long orderId, Long proposedBy,
                              LocalDateTime proposedAt, String location, String note, String status,
                              LocalDateTime createdAt, LocalDateTime updatedAt) {}
    public record ProductInfo(Long id, String title, String description, BigDecimal price,
                              String condition, String location, String status, Integer stock, String image) {}
    public record Conversation(Long id, String kind, String peerName, ProductInfo product,
                               Long buyerId, Long sellerId, String lastMessage, Long unread, LocalDateTime updatedAt,
                               boolean modelEnabled) {}
    public record Message(Long id, Long senderId, String content, String action, Long appointmentId,
                          String appointmentStatus, LocalDateTime proposedAt, String location, String note, Long orderId,
                          Long targetId, LocalDateTime createdAt, boolean modelGenerated) {}
    public record TicketProgress(long id, String status, LocalDateTime updatedAt) {}
    public record ThreadView(Conversation conversation, List<Message> messages, TicketProgress ticket) {}
}
