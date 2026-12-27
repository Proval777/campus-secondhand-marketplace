package com.campus.market.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.campus.market.common.ApiResponse;
import com.campus.market.dto.ProductDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService service;

    @GetMapping
    public ApiResponse<IPage<ProductDtos.View>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String school,
            @RequestParam(required = false) String campus,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.search(keyword, categoryId, school, campus, sort, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductDtos.View> detail(@PathVariable Long id, Authentication auth) {
        Long currentUserId = auth != null && auth.getPrincipal() instanceof Long uid ? uid : null;
        return ApiResponse.ok(service.detail(id, currentUserId));
    }

    @PostMapping
    public ApiResponse<ProductDtos.View> create(@Valid @RequestBody ProductDtos.Save r) {
        return ApiResponse.ok(service.create(CurrentUser.id(), r));
    }

    @PutMapping("/{id}")
    public ApiResponse<ProductDtos.View> update(@PathVariable Long id,
                                                 @Valid @RequestBody ProductDtos.Save r) {
        return ApiResponse.ok(service.update(CurrentUser.id(), id, r));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(CurrentUser.id(), id);
        return ApiResponse.ok();
    }

    @PutMapping("/{id}/status")
    public ApiResponse<ProductDtos.View> status(@PathVariable Long id, @Valid @RequestBody ProductDtos.Status request) {
        return ApiResponse.ok(service.status(CurrentUser.id(), id, request.status()));
    }
}
