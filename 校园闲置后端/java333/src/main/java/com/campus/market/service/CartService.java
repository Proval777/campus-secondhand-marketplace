package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.BusinessException;
import com.campus.market.dto.CartDtos;
import com.campus.market.entity.*;
import com.campus.market.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CartService {
    private final CartItemMapper carts;
    private final ProductMapper products;
    private final ProductImageMapper images;
    private final UserMapper users;

    @Transactional
    public CartDtos.View add(Long userId, CartDtos.Add r) {
        users.findForUpdate(userId);
        var p = available(r.productId());
        if (p.getSellerId().equals(userId)) throw BusinessException.badRequest("不能购买自己的商品");
        if (r.quantity() > p.getStock()) throw BusinessException.badRequest("库存不足");
        var item = carts.selectOne(Wrappers.<CartItem>lambdaQuery()
                .eq(CartItem::getUserId, userId)
                .eq(CartItem::getProductId, r.productId()));
        if (item == null) {
            item = new CartItem();
            item.setUserId(userId);
            item.setProductId(r.productId());
            item.setQuantity(r.quantity());
            item.setSelected(true);
            carts.insert(item);
        } else {
            if ((long) item.getQuantity() + r.quantity() > p.getStock()) throw BusinessException.badRequest("库存不足");
            item.setQuantity(item.getQuantity() + r.quantity());
            carts.updateById(item);
        }
        return view(item, p, firstImageOf(p.getId()));
    }

    public List<CartDtos.View> list(Long userId) {
        var cartItems = carts.selectList(Wrappers.<CartItem>lambdaQuery()
                .eq(CartItem::getUserId, userId).orderByDesc(CartItem::getUpdatedAt));
        if (cartItems.isEmpty()) return List.of();

        var productIds = cartItems.stream().map(CartItem::getProductId).toList();
        var productMap = products.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
        var imageMap = batchFirstImages(productIds);

        return cartItems.stream().map(i -> {
            var p = productMap.get(i.getProductId());
            return view(i, p, imageMap.get(i.getProductId()));
        }).toList();
    }

    @Transactional
    public CartDtos.View update(Long userId, Long id, CartDtos.Update r) {
        var locked = carts.lockOwned(userId, List.of(id));
        if (locked.isEmpty()) throw BusinessException.notFound("购物车项不存在");
        var item = locked.get(0);
        var p = available(item.getProductId());
        if (r.quantity() > p.getStock()) throw BusinessException.badRequest("库存不足");
        item.setQuantity(r.quantity());
        if (r.selected() != null) item.setSelected(r.selected());
        carts.updateById(item);
        return view(item, p, firstImageOf(p.getId()));
    }

    public void delete(Long userId, Long id) {
        carts.deleteById(owned(userId, id));
    }

    private CartItem owned(Long userId, Long id) {
        var i = carts.selectById(id);
        if (i == null) throw BusinessException.notFound("购物车项不存在");
        if (!i.getUserId().equals(userId)) throw BusinessException.forbidden("无权操作");
        return i;
    }

    private Product available(Long id) {
        var p = products.selectById(id);
        if (p == null || !"ON_SALE".equals(p.getStatus())) throw BusinessException.badRequest("商品不可购买");
        return p;
    }

    private String firstImageOf(Long productId) {
        return images.selectList(Wrappers.<ProductImage>lambdaQuery()
                        .eq(ProductImage::getProductId, productId)
                        .orderByAsc(ProductImage::getSortNo))
                .stream().findFirst().map(ProductImage::getImageUrl).orElse(null);
    }

    private Map<Long, String> batchFirstImages(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) return Collections.emptyMap();
        var all = images.selectList(Wrappers.<ProductImage>lambdaQuery()
                .in(ProductImage::getProductId, productIds)
                .orderByAsc(ProductImage::getSortNo));
        Map<Long, String> result = new HashMap<>();
        for (var img : all) {
            result.putIfAbsent(img.getProductId(), img.getImageUrl());
        }
        return result;
    }

    private CartDtos.View view(CartItem i, Product p, String image) {
        return new CartDtos.View(i.getId(), i.getProductId(),
                p == null ? null : p.getTitle(), p == null ? null : p.getPrice(),
                p == null ? null : p.getStock(), p == null ? null : p.getStatus(),
                i.getQuantity(), i.getSelected(), image,
                p == null ? null : p.getConditionLevel(), p == null ? null : p.getSchool(),
                p == null ? null : p.getCampus(), p == null ? null : p.getTradeLocation(),
                p == null ? null : p.getSellerId());
    }
}
