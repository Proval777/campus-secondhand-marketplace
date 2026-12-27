package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.ChatDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.ChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/conversations")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService service;
    @GetMapping public ApiResponse<List<ChatDtos.Conversation>> list() {
        return ApiResponse.ok(service.list(CurrentUser.id()));
    }
    @PostMapping public ApiResponse<ChatDtos.Conversation> open(@Valid @RequestBody ChatDtos.Open request) {
        return ApiResponse.ok(service.open(CurrentUser.id(), request));
    }
    @GetMapping("/{id}/messages") public ApiResponse<ChatDtos.ThreadView> messages(@PathVariable Long id, @RequestParam(defaultValue="0") long after) {
        return ApiResponse.ok(service.messages(CurrentUser.id(), id, after));
    }
    @PostMapping("/{id}/messages") public ApiResponse<ChatDtos.ThreadView> send(@PathVariable Long id, @Valid @RequestBody ChatDtos.Send request) {
        return ApiResponse.ok(service.send(CurrentUser.id(), id, request));
    }
    @PostMapping("/{id}/tickets") public ApiResponse<ChatDtos.ThreadView> ticket(@PathVariable Long id, @Valid @RequestBody ChatDtos.Ticket request) {
        return ApiResponse.ok(service.ticket(CurrentUser.id(), id, request.reason()));
    }
    @PostMapping("/{id}/appointments") public ApiResponse<ChatDtos.ThreadView> propose(@PathVariable Long id, @Valid @RequestBody ChatDtos.AppointmentCreate request) {
        return ApiResponse.ok(service.proposeAppointment(CurrentUser.id(), id, request));
    }
    @PostMapping("/{id}/appointments/{appointmentId}") public ApiResponse<ChatDtos.ThreadView> respond(@PathVariable Long id,
            @PathVariable Long appointmentId, @Valid @RequestBody ChatDtos.AppointmentAction request) {
        return ApiResponse.ok(service.respondAppointment(CurrentUser.id(), id, appointmentId, request.status()));
    }
}
