package com.campus.market.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.market.common.BusinessException;
import com.campus.market.dto.ProductDtos;
import com.campus.market.entity.*;
import com.campus.market.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {
    private final ProductMapper products;
    private final ProductImageMapper images;
    private final CategoryMapper categories;
    private final UserMapper users;
    private final FavoriteMapper favorites;
    private final UploadService uploads;

    public IPage<ProductDtos.View> search(String keyword, Long categoryId, String school, String campus,
                                         String sort, int page, int size) {
        var query = Wrappers.<Product>lambdaQuery().eq(Product::getStatus, "ON_SALE")
                .gt(Product::getStock, 0)
                .eq(categoryId != null, Product::getCategoryId, categoryId)
                .eq(school != null && !school.isBlank(), Product::getSchool, school)
                .eq(campus != null && !campus.isBlank(), Product::getCampus, campus)
                .and(keyword != null && !keyword.isBlank(),
                        q -> q.like(Product::getTitle, keyword).or().like(Product::getDescription, keyword));
        if ("priceAsc".equals(sort)) query.orderByAsc(Product::getPrice);
        else if ("priceDesc".equals(sort)) query.orderByDesc(Product::getPrice);
        query.orderByDesc(Product::getCreatedAt).orderByDesc(Product::getId);
        var result = products.selectPage(new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 50)), query);
        var views = views(result.getRecords()).stream().collect(Collectors.toMap(ProductDtos.View::id, v -> v));
        return result.convert(product -> views.get(product.getId()));
    }

    public ProductDtos.View detail(Long id, Long currentUserId) {
        var product = products.selectById(id);
        if (product == null) throw BusinessException.notFound("商品不存在");
        boolean owner = currentUserId != null && currentUserId.equals(product.getSellerId());
        if (!"ON_SALE".equals(product.getStatus()) && !owner)
            throw BusinessException.badRequest("商品已下架或售罄");
        products.incrementViewCount(id);
        product.setViewCount(Optional.ofNullable(product.getViewCount()).orElse(0) + 1);
        return views(List.of(product)).get(0);
    }

    public List<ProductDtos.View> mine(Long sellerId, String status) {
        var query = Wrappers.<Product>lambdaQuery().eq(Product::getSellerId, sellerId);
        if ("LOW_STOCK".equals(status)) query.eq(Product::getStatus, "ON_SALE").le(Product::getStock, 2);
        else query.eq(status != null && !status.isBlank(), Product::getStatus, status);
        return views(products.selectList(query.orderByDesc(Product::getCreatedAt).orderByDesc(Product::getId)));
    }

    @Transactional
    public ProductDtos.View create(Long sellerId, ProductDtos.Save request) {
        var product = fill(new Product(), sellerId, request);
        product.setStatus("ON_SALE");
        product.setVersion(0);
        product.setViewCount(0);
        product.setSoldCount(0);
        products.insert(product);
        replaceImages(product.getId(), request.imageUrls());
        return views(List.of(product)).get(0);
    }

    @Transactional
    public ProductDtos.View update(Long sellerId, Long id, ProductDtos.Save request) {
        var product = owned(sellerId, id);
        if ("SOLD".equals(product.getStatus())) throw BusinessException.badRequest("已售商品不能修改");
        fill(product, sellerId, request);
        if (products.updateById(product) != 1) throw BusinessException.badRequest("商品已更新，请重试");
        replaceImages(id, request.imageUrls());
        return views(List.of(product)).get(0);
    }

    @Transactional
    public ProductDtos.View status(Long sellerId, Long id, String status) {
        var product = owned(sellerId, id);
        if ("ON_SALE".equals(status) && product.getStock() <= 0)
            throw BusinessException.badRequest("商品已售罄，请补充库存后上架");
        product.setStatus(status);
        if (products.updateById(product) != 1) throw BusinessException.badRequest("商品已更新，请重试");
        return views(List.of(product)).get(0);
    }

    @Transactional
    public void delete(Long sellerId, Long id) {
        products.deleteById(owned(sellerId, id).getId());
    }

    private Product owned(Long userId, Long id) {
        var product = products.findForUpdate(id);
        if (product == null) throw BusinessException.notFound("商品不存在");
        if (!product.getSellerId().equals(userId)) throw BusinessException.forbidden("无权操作该商品");
        return product;
    }

    private Product fill(Product product, Long sellerId, ProductDtos.Save request) {
        var category = categories.selectById(request.categoryId());
        if (category == null || !Boolean.TRUE.equals(category.getEnabled()))
            throw BusinessException.badRequest("分类不存在");
        var seller = users.selectById(sellerId);
        if (seller == null) throw BusinessException.notFound("用户不存在");
        uploads.requireOwned(sellerId, request.imageUrls());
        product.setSellerId(sellerId);
        product.setCategoryId(request.categoryId());
        product.setTitle(request.title().trim());
        product.setDescription(request.description());
        if (request.defects() != null) product.setDefects(request.defects().trim());
        if (request.accessories() != null) product.setAccessories(request.accessories().trim());
        product.setPrice(request.price());
        product.setOriginalPrice(request.originalPrice());
        product.setConditionLevel(request.conditionLevel());
        product.setSchool(seller.getSchool());
        product.setCampus(request.campus() == null || request.campus().isBlank() ? seller.getCampus() : request.campus().trim());
        product.setTradeLocation(request.tradeLocation());
        product.setStock(request.stock());
        return product;
    }

    private void replaceImages(Long id, List<String> urls) {
        images.delete(Wrappers.<ProductImage>lambdaQuery().eq(ProductImage::getProductId, id));
        for (int index = 0; index < urls.size(); index++) {
            var image = new ProductImage();
            image.setProductId(id);
            image.setImageUrl(urls.get(index));
            image.setSortNo(index);
            images.insert(image);
        }
    }

    private List<ProductDtos.View> views(List<Product> list) {
        if (list.isEmpty()) return List.of();
        var ids = list.stream().map(Product::getId).toList();
        var imageMap = images.selectList(Wrappers.<ProductImage>lambdaQuery().in(ProductImage::getProductId, ids)
                .orderByAsc(ProductImage::getSortNo)).stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId,
                        Collectors.mapping(ProductImage::getImageUrl, Collectors.toList())));
        var sellerMap = users.selectBatchIds(list.stream().map(Product::getSellerId).distinct().toList()).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));
        var categoryMap = categories.selectList(null).stream().collect(Collectors.toMap(Category::getId, Category::getName));
        var likes = favorites.selectList(Wrappers.<Favorite>lambdaQuery().in(Favorite::getProductId, ids)).stream()
                .collect(Collectors.groupingBy(Favorite::getProductId, Collectors.counting()));
        return list.stream().map(product -> new ProductDtos.View(
                product.getId(), product.getSellerId(), product.getCategoryId(), product.getTitle(),
                product.getDescription(), product.getPrice(), product.getOriginalPrice(), product.getConditionLevel(),
                product.getCampus(), product.getTradeLocation(), product.getStatus(), product.getStock(),
                product.getViewCount(), product.getSoldCount(), imageMap.getOrDefault(product.getId(), List.of()),
                product.getCreatedAt(), product.getSchool(), sellerMap.getOrDefault(product.getSellerId(), "校园用户"),
                categoryMap.getOrDefault(product.getCategoryId(), "其他"), likes.getOrDefault(product.getId(), 0L),
                product.getDefects(), product.getAccessories()
        )).toList();
    }
}
