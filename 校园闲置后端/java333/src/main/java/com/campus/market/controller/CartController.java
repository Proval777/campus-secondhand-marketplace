package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.CartDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.CartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService service;

    @GetMapping
    public ApiResponse<List<CartDtos.View>> list() {
        return ApiResponse.ok(service.list(CurrentUser.id()));
    }

    @PostMapping
    public ApiResponse<CartDtos.View> add(@Valid @RequestBody CartDtos.Add r) {
        return ApiResponse.ok(service.add(CurrentUser.id(), r));
    }

    @PutMapping("/{id}")
    public ApiResponse<CartDtos.View> update(@PathVariable Long id,
                                              @Valid @RequestBody CartDtos.Update r) {
        return ApiResponse.ok(service.update(CurrentUser.id(), id, r));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(CurrentUser.id(), id);
        return ApiResponse.ok();
    }
}