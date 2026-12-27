package com.campus.market.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class StaffDtos {
    private StaffDtos() {}
    public record Account(String username) {}
    public record Note(@NotBlank @Size(max = 1000) String text) {}
    public record Ticket(long id, String status, String college, String campus, String requester, String reason,
                         String handledBy, LocalDateTime createdAt, LocalDateTime updatedAt, LocalDateTime resolvedAt) {}
    public record Entry(long id, String type, String content, LocalDateTime createdAt) {}
    public record Detail(Ticket ticket, List<Entry> messages) {}
    public record Queue(List<Ticket> tickets, boolean hasMore) {}
}
