package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.entity.Category;
import com.campus.market.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService service;

    @GetMapping
    public ApiResponse<List<Category>> list() {
        return ApiResponse.ok(service.list());
    }
}