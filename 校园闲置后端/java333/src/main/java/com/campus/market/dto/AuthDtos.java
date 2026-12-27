package com.campus.market.dto;

import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {}
    public record Register(@NotBlank @Size(min=3,max=40) String username,
                           @NotBlank @Size(min=6,max=40) String password,
                           @NotBlank @Size(max=40) String nickname,
                           @Pattern(regexp="^$|^1\\d{10}$", message="手机号格式不正确") String phone,
                           @Email String email, String campus) {}
    public record Login(@NotBlank @Size(max=100) String school,
                        @NotBlank @Size(max=40) String name,
                        @NotBlank @Pattern(regexp="^\\d{6,20}$", message="学号格式不正确") String studentId,
                        @Size(max=100) String campus, @Size(max=72) String accessCode) {}
    public record Profile(@NotBlank @Size(max=40) String name,
                          @NotBlank @Size(max=100) String school,
                          @Size(max=100) String major,
                          @Size(max=20) String grade,
                          @Size(max=255) String bio, @Size(max=100) String campus) {}
    public record Me(Long id, String name, String school, String studentId, String major,
                     String grade, String bio, String avatarUrl, String campus) {}
    public record Token(String token, Long userId, String username, String nickname,
                        String school, String studentId, String campus) {}
}
