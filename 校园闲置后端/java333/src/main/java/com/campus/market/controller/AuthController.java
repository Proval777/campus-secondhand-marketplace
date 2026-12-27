package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.AuthDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.security.PilotAccess;
import com.campus.market.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService service;
    private final PilotAccess pilot;

    public record Config(boolean accessCodeRequired) {}

    @GetMapping("/config")
    public ApiResponse<Config> config() {
        return ApiResponse.ok(new Config(pilot.enabled()));
    }

    @PostMapping("/register")
    public ApiResponse<AuthDtos.Token> register(@Valid @RequestBody AuthDtos.Register request) {
        return ApiResponse.ok(service.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<AuthDtos.Token> login(@Valid @RequestBody AuthDtos.Login request) {
        return ApiResponse.ok(service.login(request));
    }

    @GetMapping("/me")
    public ApiResponse<AuthDtos.Me> me() {
        return ApiResponse.ok(service.me(CurrentUser.id()));
    }

    @PutMapping("/me")
    public ApiResponse<AuthDtos.Me> updateProfile(@Valid @RequestBody AuthDtos.Profile request) {
        return ApiResponse.ok(service.updateProfile(CurrentUser.id(), request));
    }
}
