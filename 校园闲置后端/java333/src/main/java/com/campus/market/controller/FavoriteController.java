package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.FavoriteDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.FavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoriteController {
    private final FavoriteService service;

    @GetMapping
    public ApiResponse<List<FavoriteDtos.View>> list() { return ApiResponse.ok(service.list(CurrentUser.id())); }

    @PostMapping("/{productId}")
    public ApiResponse<FavoriteDtos.View> add(@PathVariable Long productId) { return ApiResponse.ok(service.add(CurrentUser.id(), productId)); }

    @DeleteMapping("/{productId}")
    public ApiResponse<Void> remove(@PathVariable Long productId) { service.remove(CurrentUser.id(), productId); return ApiResponse.ok(); }
}
