package com.campus.market.security;

import com.campus.market.common.BusinessException;
import com.campus.market.dto.AuthDtos;
import com.campus.market.entity.User;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Component
public final class PilotAccess {
    private static final String INVALID = "试用身份信息或访问码不匹配";
    private record Key(String school, String studentId) {}
    private record Entry(String school, String campus, String name, String studentId, String codeSha256) {}
    private final boolean enabled;
    private final Map<Key, Entry> roster;

    public PilotAccess(Environment environment, ObjectMapper json,
                       @Value("${app.pilot.roster:}") String file,
                       @Value("${app.jwt.secret}") String jwtSecret) {
        enabled = environment.acceptsProfiles(Profiles.of("pilot"));
        if (!enabled) {
            roster = Map.of();
            return;
        }
        if (jwtSecret.length() < 48 || jwtSecret.equals("change-this-development-secret-key-at-least-32-bytes"))
            throw new IllegalStateException("试用模式需要设置至少 48 字符的独立 JWT_SECRET");
        if (file.isBlank()) throw new IllegalStateException("试用模式需要设置 APP_PILOT_ROSTER");
        roster = load(json, Path.of(file));
    }

    private Map<Key, Entry> load(ObjectMapper json, Path path) {
        var loaded = new HashMap<Key, Entry>();
        try (var stream = Files.newInputStream(path)) {
            List<Entry> entries = json.readValue(stream, new TypeReference<>() {});
            if (entries == null || entries.isEmpty()) throw new IllegalStateException("试用名单不能为空");
            for (var entry : entries) {
                if (entry == null || !validText(entry.school(), 100) || !validText(entry.campus(), 100)
                        || !validText(entry.name(), 40) || entry.studentId() == null || !entry.studentId().matches("[0-9]{6,20}")
                        || entry.codeSha256() == null || !entry.codeSha256().matches("[a-fA-F0-9]{64}"))
                    throw new IllegalStateException("试用名单包含无效条目");
                if (loaded.putIfAbsent(new Key(entry.school(), entry.studentId()), entry) != null)
                    throw new IllegalStateException("试用名单内同一学校的学号重复");
            }
        } catch (IOException e) {
            throw new IllegalStateException("试用名单无法读取，请检查文件路径和 JSON 格式");
        }
        return Map.copyOf(loaded);
    }

    public boolean enabled() { return enabled; }

    public void requireLogin(AuthDtos.Login request) {
        if (!enabled) return;
        String code = request.accessCode();
        var entry = roster.get(new Key(request.school(), request.studentId()));
        if (entry == null || !entry.name().equals(request.name()) || !entry.campus().equals(request.campus())
                || code == null || !code.matches("[a-fA-F0-9]{48}")
                || !MessageDigest.isEqual(sha256(code), HexFormat.of().parseHex(entry.codeSha256())))
            throw BusinessException.forbidden(INVALID);
    }

    public void requireIdentity(User user, AuthDtos.Profile profile) {
        if (!enabled) return;
        var entry = roster.get(new Key(user.getSchool(), user.getStudentId()));
        if (entry == null || !entry.school().equals(profile.school()) || !entry.name().equals(profile.name())
                || !entry.campus().equals(profile.campus()))
            throw BusinessException.forbidden("试用期间，学校、校区和姓名由名单确定。如需调整，请联系试用管理员。");
    }

    boolean acceptsSession(User user) {
        if (!enabled) return true;
        if (user == null || !"ACTIVE".equals(user.getStatus())) return false;
        var entry = roster.get(new Key(user.getSchool(), user.getStudentId()));
        return entry != null && entry.name().equals(user.getNickname()) && entry.campus().equals(user.getCampus());
    }

    private static boolean validText(String text, int max) {
        return text != null && !text.isBlank() && text.length() <= max && text.equals(text.strip());
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
