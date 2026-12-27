package com.campus.market.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.ApiResponse;
import com.campus.market.entity.User;
import com.campus.market.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/schools")
@RequiredArgsConstructor
public class SchoolController {
    private final UserMapper users;
    public record School(String name, List<String> campuses) {}

    @GetMapping
    public ApiResponse<List<School>> list() {
        Map<String, Set<String>> options = new LinkedHashMap<>();
        options.put("安徽信息工程学院", new LinkedHashSet<>(List.of("新芜校区", "文津校区")));
        options.put("安徽师范大学", new LinkedHashSet<>(List.of("花津校区", "赭山校区", "天门山校区")));
        options.put("安徽工程大学", new LinkedHashSet<>(List.of("本部校区", "国际工程师学院校区")));
        options.put("合肥工业大学", new LinkedHashSet<>(List.of("屯溪路校区", "翡翠湖校区", "宣城校区")));
        users.selectList(Wrappers.<User>lambdaQuery().select(User::getSchool, User::getCampus)
                .isNotNull(User::getSchool)).forEach(user -> {
            var campuses = options.computeIfAbsent(user.getSchool(), name -> new LinkedHashSet<>());
            if (user.getCampus() != null && !user.getCampus().isBlank()) campuses.add(user.getCampus());
        });
        return ApiResponse.ok(options.entrySet().stream()
                .map(entry -> new School(entry.getKey(), new ArrayList<>(entry.getValue()))).toList());
    }
}
