package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.BusinessException;
import com.campus.market.dto.AuthDtos;
import com.campus.market.entity.User;
import com.campus.market.mapper.UserMapper;
import com.campus.market.security.JwtService;
import com.campus.market.security.PilotAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserMapper users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PilotAccess pilot;
    public AuthDtos.Token register(AuthDtos.Register request) {
        if (pilot.enabled()) throw BusinessException.forbidden("试用模式仅允许名单内同学通过访问码登录");
        if (users.selectCount(Wrappers.<User>lambdaQuery().eq(User::getUsername, request.username())) > 0)
            throw BusinessException.badRequest("用户名已存在");
        var user = new User();
        user.setUsername(request.username()); user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname()); user.setPhone(blankToNull(request.phone()));
        user.setEmail(blankToNull(request.email())); user.setCampus(blankToNull(request.campus()));
        user.setRole("USER"); user.setStatus("ACTIVE");
        users.insert(user);
        return token(user);
    }
    public AuthDtos.Token login(AuthDtos.Login request) {
        pilot.requireLogin(request);
        var user = users.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getSchool, request.school())
                .eq(User::getStudentId, request.studentId()));
        if (user == null) {
            user = new User();
            user.setUsername(request.studentId() + "_" + UUID.randomUUID().toString().substring(0, 8));
            user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            user.setNickname(request.name());
            user.setSchool(request.school());
            user.setStudentId(request.studentId());
            user.setCampus(campus(request.campus(), request.school()));
            user.setRole("USER");
            user.setStatus("ACTIVE");
            users.insert(user);
        } else {
            if (!"ACTIVE".equals(user.getStatus())) throw BusinessException.forbidden("账号已停用");
            user.setNickname(request.name());
            if (request.campus() != null && !request.campus().isBlank()) user.setCampus(request.campus().trim());
            users.updateById(user);
        }
        if (!"ACTIVE".equals(user.getStatus())) throw BusinessException.forbidden("账号已停用");
        return token(user);
    }
    public AuthDtos.Me me(Long userId) {
        return profile(users.selectById(userId));
    }
    public AuthDtos.Me updateProfile(Long userId, AuthDtos.Profile request) {
        var user = users.selectById(userId);
        if (user == null) throw BusinessException.notFound("用户不存在");
        pilot.requireIdentity(user, request);
        user.setNickname(request.name()); user.setSchool(request.school());
        user.setCampus(campus(request.campus(), request.school()));
        user.setMajor(request.major()); user.setGrade(request.grade()); user.setBio(request.bio());
        users.updateById(user);
        return profile(user);
    }
    private AuthDtos.Token token(User user) {
        return new AuthDtos.Token(jwtService.create(user.getId(), user.getUsername()), user.getId(), user.getUsername(),
                user.getNickname(), user.getSchool(), user.getStudentId(), user.getCampus());
    }
    private AuthDtos.Me profile(User user) {
        if (user == null) throw BusinessException.notFound("用户不存在");
        return new AuthDtos.Me(user.getId(), user.getNickname(), user.getSchool(), user.getStudentId(),
                user.getMajor(), user.getGrade(), user.getBio(), user.getAvatarUrl(), user.getCampus());
    }
    private String campus(String value, String school) {
        if (value != null && !value.isBlank()) return value.trim();
        return "安徽信息工程学院".equals(school) ? "新芜校区" : "主校区";
    }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value; }
}
