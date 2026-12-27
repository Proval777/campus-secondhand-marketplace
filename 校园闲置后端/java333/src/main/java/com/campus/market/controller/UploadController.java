package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.UploadService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/uploads")
@RequiredArgsConstructor
public class UploadController {
    private final UploadService service;
    @PostMapping(consumes = "multipart/form-data")
    public ApiResponse<UploadService.Result> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.save(CurrentUser.id(), file));
    }
}
