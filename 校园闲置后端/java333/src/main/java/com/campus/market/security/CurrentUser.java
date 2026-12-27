package com.campus.market.security;

import com.campus.market.common.BusinessException;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {
    private CurrentUser() {}
    public static Long id() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long id)) throw new BusinessException(401, "请先登录");
        return id;
    }
}
