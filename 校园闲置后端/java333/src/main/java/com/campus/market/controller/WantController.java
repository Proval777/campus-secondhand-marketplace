package com.campus.market.controller;

import com.campus.market.common.ApiResponse;
import com.campus.market.dto.WantDtos;
import com.campus.market.security.CurrentUser;
import com.campus.market.service.WantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/wants")
@RequiredArgsConstructor
public class WantController {
    private final WantService wants;

    @GetMapping
    public ApiResponse<WantDtos.Feed> list(@RequestParam(defaultValue = "false") boolean mine,
                                           @RequestParam(defaultValue = "1") int page) {
        return ApiResponse.ok(wants.list(CurrentUser.id(), mine, page));
    }

    @PostMapping
    public ApiResponse<Long> create(@Valid @RequestBody WantDtos.Create request) {
        return ApiResponse.ok(wants.create(CurrentUser.id(), request));
    }

    @GetMapping("/unread")
    public ApiResponse<Long> unread() {
        return ApiResponse.ok(wants.unread(CurrentUser.id()));
    }

    @GetMapping("/{id}/matches")
    public ApiResponse<List<WantDtos.Match>> matches(@PathVariable long id) {
        return ApiResponse.ok(wants.matches(CurrentUser.id(), id));
    }

    @PostMapping("/{id}/seen")
    public ApiResponse<Void> seen(@PathVariable long id, @Valid @RequestBody WantDtos.Seen request) {
        wants.seen(CurrentUser.id(), id, request.throughProductId());
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/close")
    public ApiResponse<Void> close(@PathVariable long id) {
        wants.close(CurrentUser.id(), id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/offers")
    public ApiResponse<WantDtos.OfferResult> offer(@PathVariable long id, @Valid @RequestBody WantDtos.Offer request) {
        return ApiResponse.ok(wants.offer(CurrentUser.id(), id, request));
    }
}
