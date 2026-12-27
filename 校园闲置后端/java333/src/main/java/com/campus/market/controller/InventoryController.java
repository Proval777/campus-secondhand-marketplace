package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.ProductDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final ProductService service;

    @GetMapping
    public ApiResponse<List<ProductDtos.View>> mine(@RequestParam(required = false) String status) {
        return ApiResponse.ok(service.mine(CurrentUser.id(), status));
    }
}
