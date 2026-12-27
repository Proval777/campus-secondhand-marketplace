package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.entity.Category;
import com.campus.market.mapper.CategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {
    private final CategoryMapper categories;

    public List<Category> list() {
        return categories.selectList(Wrappers.<Category>lambdaQuery()
                .eq(Category::getEnabled, true)
                .orderByAsc(Category::getSortNo));
    }
}