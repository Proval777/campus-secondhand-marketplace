package com.campus.market;

import com.campus.market.entity.User;
import com.campus.market.mapper.UserMapper;
import com.campus.market.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pilot_access;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=pilot-configuration-test-key-at-least-forty-eight-characters"
})
@ActiveProfiles("pilot")
@AutoConfigureMockMvc
class PilotAccessIntegrationTest {
    private static final String CODE = "1234567890abcdef1234567890abcdef1234567890abcdef";
    private static final String SCHOOL = "试用验证大学";
    private static final String CAMPUS = "南校区";
    private static final String STUDENT = "90120001";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserMapper users;
    @Autowired JwtService sessions;

    @DynamicPropertySource
    static void roster(DynamicPropertyRegistry registry) throws Exception {
        Path file = Files.createTempFile("campus-pilot-test-roster", ".json");
        file.toFile().deleteOnExit();
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(CODE.getBytes(StandardCharsets.UTF_8)));
        try {
            new ObjectMapper().writeValue(file.toFile(), new Object[]{Map.of(
                    "school", SCHOOL, "campus", CAMPUS, "name", "试用同学", "studentId", STUDENT, "codeSha256", digest)});
        } catch (IOException e) {
            throw new IllegalStateException("Could not create test roster", e);
        }
        registry.add("app.pilot.roster", file::toString);
    }

    @Test void pilotRequiresIndividualCodeAndProtectsVerifiedIdentity() throws Exception {
        mvc.perform(get("/api/auth/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessCodeRequired").value(true));
        var identity = Map.of("name", "试用同学", "school", SCHOOL, "campus", CAMPUS, "studentId", STUDENT);
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(identity))).andExpect(status().isForbidden());
        var login = new java.util.HashMap<>(identity);
        login.put("accessCode", "0".repeat(48));
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(login))).andExpect(status().isForbidden());
        login.put("accessCode", CODE);
        login.put("campus", "其他校区");
        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(login))).andExpect(status().isForbidden());
        login.put("campus", CAMPUS);
        var response = mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsBytes(login))).andExpect(status().isOk()).andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain(CODE);
        String session = "Bearer " + json.readTree(body).at("/data/token").asText();
        mvc.perform(get("/v3/api-docs").header("Authorization", session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").header("Authorization", session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.campus").value(CAMPUS));
        var profile = new java.util.HashMap<>(Map.of("name", "试用同学", "school", SCHOOL, "campus", CAMPUS, "major", "软件工程"));
        mvc.perform(put("/api/auth/me").header("Authorization", session).contentType("application/json")
                .content(json.writeValueAsBytes(profile))).andExpect(status().isOk());
        profile.put("name", "其他姓名");
        mvc.perform(put("/api/auth/me").header("Authorization", session).contentType("application/json")
                .content(json.writeValueAsBytes(profile))).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/register").contentType("application/json")
                .content("{\"username\":\"legacy\",\"password\":\"legacy-test\",\"nickname\":\"旧账号\"}"))
                .andExpect(status().isForbidden());

        var unlisted = new User();
        unlisted.setUsername("outside-pilot");
        unlisted.setNickname("名单外学生");
        unlisted.setSchool(SCHOOL);
        unlisted.setCampus(CAMPUS);
        unlisted.setStudentId("90120002");
        unlisted.setPasswordHash("test-only");
        unlisted.setRole("USER");
        unlisted.setStatus("ACTIVE");
        users.insert(unlisted);
        String oldSession = "Bearer " + sessions.create(unlisted.getId(), unlisted.getUsername());
        mvc.perform(get("/api/auth/me").header("Authorization", oldSession)).andExpect(status().isUnauthorized());
    }
}
