package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.BusinessException;
import com.campus.market.dto.FavoriteDtos;
import com.campus.market.entity.Favorite;
import com.campus.market.entity.Product;
import com.campus.market.entity.ProductImage;
import com.campus.market.mapper.FavoriteMapper;
import com.campus.market.mapper.ProductImageMapper;
import com.campus.market.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FavoriteService {
    private final FavoriteMapper favorites;
    private final ProductMapper products;
    private final ProductImageMapper images;
    private final com.campus.market.mapper.UserMapper users;

    public List<FavoriteDtos.View> list(Long userId) {
        var favs = favorites.selectList(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId).orderByDesc(Favorite::getCreatedAt));
        if (favs.isEmpty()) return List.of();

        var productIds = favs.stream().map(Favorite::getProductId).toList();
        var productMap = products.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
        var imageMap = batchFirstImages(productIds);

        return favs.stream().map(f -> {
            var p = productMap.get(f.getProductId());
            return new FavoriteDtos.View(f.getProductId(),
                    p == null ? null : p.getTitle(),
                    p == null ? null : p.getPrice(),
                    p == null ? null : p.getStatus(),
                    imageMap.get(f.getProductId()),
                    f.getCreatedAt());
        }).toList();
    }

    @Transactional
    public FavoriteDtos.View add(Long userId, Long productId) {
        users.findForUpdate(userId);
        var p = products.selectById(productId);
        if (p == null) throw BusinessException.notFound("商品不存在");
        var item = favorites.selectOne(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getProductId, productId));
        if (item == null) {
            item = new Favorite();
            item.setUserId(userId);
            item.setProductId(productId);
            favorites.insert(item);
        }
        var image = images.selectList(Wrappers.<ProductImage>lambdaQuery()
                        .eq(ProductImage::getProductId, productId)
                        .orderByAsc(ProductImage::getSortNo))
                .stream().findFirst().map(ProductImage::getImageUrl).orElse(null);
        return new FavoriteDtos.View(productId, p.getTitle(), p.getPrice(), p.getStatus(), image, item.getCreatedAt());
    }

    public void remove(Long userId, Long productId) {
        favorites.delete(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getProductId, productId));
    }

    private Map<Long, String> batchFirstImages(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) return Collections.emptyMap();
        var all = images.selectList(Wrappers.<ProductImage>lambdaQuery()
                .in(ProductImage::getProductId, productIds)
                .orderByAsc(ProductImage::getSortNo));
        Map<Long, String> result = new HashMap<>();
        for (var img : all) result.putIfAbsent(img.getProductId(), img.getImageUrl());
        return result;
    }
}
