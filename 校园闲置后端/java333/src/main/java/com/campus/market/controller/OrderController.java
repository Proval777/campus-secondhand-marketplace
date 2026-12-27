package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.OrderDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    @PostMapping
    public ApiResponse<List<OrderDtos.View>> create(@Valid @RequestBody OrderDtos.Create r) {
        return ApiResponse.ok(service.create(CurrentUser.id(), r));
    }

    @GetMapping
    public ApiResponse<List<OrderDtos.View>> mineDefault(@RequestParam(defaultValue = "buyer") String role,
                                                       @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.mine(CurrentUser.id(), role, status));
    }

    @GetMapping("/mine")
    public ApiResponse<List<OrderDtos.View>> mine(@RequestParam(defaultValue = "buyer") String role,
                                                @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.mine(CurrentUser.id(), role, status));
    }
    @GetMapping("/{id}")
    public ApiResponse<OrderDtos.View> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(CurrentUser.id(), id));
    }
    @PostMapping("/{id}/remind")
    public ApiResponse<OrderDtos.View> remind(@PathVariable Long id) {
        return ApiResponse.ok(service.remind(CurrentUser.id(), id));
    }
    @PostMapping("/{id}/refund")
    public ApiResponse<OrderDtos.View> refund(@PathVariable Long id, @Valid @RequestBody OrderDtos.Refund request) {
        return ApiResponse.ok(service.requestRefund(CurrentUser.id(), id, request.reason()));
    }
    @PostMapping("/{id}/refund/approve")
    public ApiResponse<OrderDtos.View> approve(@PathVariable Long id) {
        return ApiResponse.ok(service.reviewRefund(CurrentUser.id(), id, true));
    }
    @PostMapping("/{id}/refund/reject")
    public ApiResponse<OrderDtos.View> reject(@PathVariable Long id) {
        return ApiResponse.ok(service.reviewRefund(CurrentUser.id(), id, false));
    }

    @PostMapping("/{id}/pay")
    public ApiResponse<OrderDtos.View> pay(@PathVariable Long id) {
        return ApiResponse.ok(service.pay(CurrentUser.id(), id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<OrderDtos.View> complete(@PathVariable Long id) {
        return ApiResponse.ok(service.complete(CurrentUser.id(), id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderDtos.View> cancel(@PathVariable Long id) {
        return ApiResponse.ok(service.cancel(CurrentUser.id(), id));
    }
}
