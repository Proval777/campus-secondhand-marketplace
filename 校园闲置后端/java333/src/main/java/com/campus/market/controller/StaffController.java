package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.StaffDtos;
import com.campus.market.service.StaffQueueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class StaffController {
    private final StaffQueueService queue;

    @GetMapping("/me")
    public ApiResponse<StaffDtos.Account> me(Authentication operator) {
        return ApiResponse.ok(new StaffDtos.Account(operator.getName()));
    }

    @GetMapping("/tickets")
    public ApiResponse<StaffDtos.Queue> list(@RequestParam(defaultValue = "OPEN") String status,
                                            @RequestParam(defaultValue = "1") int page) {
        return ApiResponse.ok(queue.list(status, page));
    }

    @GetMapping("/tickets/{id}")
    public ApiResponse<StaffDtos.Detail> detail(@PathVariable long id) {
        return ApiResponse.ok(queue.detail(id));
    }

    @PostMapping("/tickets/{id}/start")
    public ApiResponse<StaffDtos.Detail> start(@PathVariable long id, Authentication operator) {
        return ApiResponse.ok(queue.begin(id, operator.getName()));
    }

    @PostMapping("/tickets/{id}/reply")
    public ApiResponse<StaffDtos.Detail> reply(@PathVariable long id, Authentication operator,
                                             @Valid @RequestBody StaffDtos.Note request) {
        return ApiResponse.ok(queue.reply(id, operator.getName(), request.text()));
    }

    @PostMapping("/tickets/{id}/resolve")
    public ApiResponse<StaffDtos.Detail> resolve(@PathVariable long id, Authentication operator,
                                               @Valid @RequestBody StaffDtos.Note request) {
        return ApiResponse.ok(queue.resolve(id, operator.getName(), request.text()));
    }
}
