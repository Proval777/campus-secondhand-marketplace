package com.campus.market.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campus.market.common.BusinessException;
import com.campus.market.dto.OrderDtos;
import com.campus.market.entity.*;
import com.campus.market.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderService {
    private final OrderMapper orders;
    private final OrderItemMapper orderItems;
    private final CartItemMapper carts;
    private final ProductMapper products;
    private final ProductImageMapper images;
    private final InventoryLogMapper logs;
    private final UserMapper users;
    private final JdbcTemplate jdbc;
    private static final Set<String> READY = Set.of("PENDING_PAYMENT", "PAID", "READY_FOR_PICKUP");

    @Transactional
    public List<OrderDtos.View> create(Long buyerId, OrderDtos.Create request) {
        var ids = request.cartItemIds().stream().distinct().sorted().toList();
        var cartItems = carts.lockOwned(buyerId, ids);
        if (cartItems.size() != ids.size()) throw BusinessException.badRequest("购物车数据已变化，请刷新后重试");
        var buyer = users.selectById(buyerId);
        var productIds = cartItems.stream().map(CartItem::getProductId).distinct().toList();
        var productMap = products.selectBatchIds(productIds).stream().collect(Collectors.toMap(Product::getId, product -> product));
        if (productMap.size() != productIds.size()) throw BusinessException.badRequest("部分商品已被删除");
        for (var product : productMap.values()) {
            if (!"ON_SALE".equals(product.getStatus())) throw BusinessException.badRequest("商品已下架或售罄");
            if (product.getSellerId().equals(buyerId)) throw BusinessException.badRequest("不能购买自己的商品");
        }
        var imageMap = firstImages(productIds);
        var sellerGroups = cartItems.stream().collect(Collectors.groupingBy(
                item -> productMap.get(item.getProductId()).getSellerId(), TreeMap::new, Collectors.toList()));
        var result = new ArrayList<OrderDtos.View>();
        for (var entry : sellerGroups.entrySet()) {
            var seller = users.selectById(entry.getKey());
            var order = new Order();
            order.setOrderNo(UUID.randomUUID().toString().replace("-", ""));
            order.setBuyerId(buyerId);
            order.setBuyerName(buyer.getNickname());
            order.setSellerId(entry.getKey());
            order.setStatus("READY_FOR_PICKUP");
            order.setContactPhone(request.contactPhone() == null ? "" : request.contactPhone());
            String location = entry.getValue().stream().map(item -> {
                var product = productMap.get(item.getProductId());
                return Objects.toString(product.getCampus(), "") + " · " + Objects.toString(product.getTradeLocation(), "校内自提");
            }).distinct().collect(Collectors.joining("；"));
            order.setTradeLocation(request.tradeLocation() == null || request.tradeLocation().isBlank()
                    ? location.substring(0, Math.min(200, location.length())) : request.tradeLocation());
            order.setBuyerRemark(request.buyerRemark());
            order.setTotalAmount(BigDecimal.ZERO);
            orders.insert(order);
            BigDecimal total = BigDecimal.ZERO;
            for (var cart : entry.getValue().stream().sorted(Comparator.comparing(CartItem::getProductId)).toList()) {
                var product = productMap.get(cart.getProductId());
                if (products.deductStock(product.getId(), cart.getQuantity()) != 1)
                    throw BusinessException.badRequest("商品“" + product.getTitle() + "”库存不足");
                var item = new OrderItem();
                item.setOrderId(order.getId());
                item.setProductId(product.getId());
                item.setProductTitle(product.getTitle());
                item.setProductImage(imageMap.get(product.getId()));
                item.setUnitPrice(product.getPrice());
                item.setQuantity(cart.getQuantity());
                item.setSubtotal(product.getPrice().multiply(BigDecimal.valueOf(cart.getQuantity())));
                item.setConditionLevel(product.getConditionLevel());
                item.setSchool(product.getSchool());
                item.setCampus(product.getCampus());
                item.setTradeLocation(product.getTradeLocation());
                item.setSellerName(seller.getNickname());
                orderItems.insert(item);
                total = total.add(item.getSubtotal());
                log(product.getId(), order.getId(), -cart.getQuantity(), "ORDER_CREATE");
            }
            order.setTotalAmount(total);
            orders.updateById(order);
            result.add(view(order));
        }
        carts.deleteBatchIds(ids);
        return result;
    }

    public List<OrderDtos.View> mine(Long userId, String role, String status) {
        var query = Wrappers.<Order>lambdaQuery();
        if ("seller".equalsIgnoreCase(role)) query.eq(Order::getSellerId, userId);
        else query.eq(Order::getBuyerId, userId);
        if ("ready".equals(status)) query.in(Order::getStatus, READY);
        else if ("done".equals(status)) query.eq(Order::getStatus, "COMPLETED");
        else if ("refund".equals(status)) query.in(Order::getStatus, "REFUND_REQUESTED", "REFUNDED");
        else query.eq(status != null && !status.isBlank() && !"all".equals(status), Order::getStatus, status);
        return orders.selectList(query.orderByDesc(Order::getCreatedAt).orderByDesc(Order::getId))
                .stream().map(this::view).toList();
    }

    public OrderDtos.View detail(Long userId, Long id) {
        return view(participant(userId, id, false));
    }

    void validatePickupAppointment(long userId, long orderId, long buyerId, Long sellerId, Long productId) {
        var order = participant(userId, orderId, true);
        if (!order.getBuyerId().equals(buyerId) || !order.getSellerId().equals(sellerId)
                || loadItems(orderId).stream().noneMatch(item -> item.getProductId().equals(productId)))
            throw BusinessException.badRequest("订单与当前商品会话不匹配");
        if (!READY.contains(order.getStatus())) throw BusinessException.badRequest("只有待取货订单可以关联面交邀约");
    }

    @Transactional
    public OrderDtos.View pay(Long userId, Long id) {
        var order = buyer(userId, id);
        if (!"PENDING_PAYMENT".equals(order.getStatus())) throw BusinessException.badRequest("订单状态不允许此操作");
        // This legacy route only confirms an offline order. It performs no payment.
        order.setStatus("READY_FOR_PICKUP");
        orders.updateById(order);
        return view(order);
    }

    @Transactional
    public OrderDtos.View complete(Long userId, Long id) {
        var order = buyer(userId, id);
        if ("COMPLETED".equals(order.getStatus())) return view(order);
        if (!READY.contains(order.getStatus())) throw BusinessException.badRequest("当前订单不能确认收货");
        for (var item : loadItems(id)) products.changeSoldCount(item.getProductId(), item.getQuantity());
        order.setStatus("COMPLETED");
        order.setCompletedAt(LocalDateTime.now());
        orders.updateById(order);
        return view(order);
    }

    @Transactional
    public OrderDtos.View cancel(Long userId, Long id) {
        var order = participant(userId, id, true);
        if ("CANCELLED".equals(order.getStatus())) return view(order);
        if (!READY.contains(order.getStatus())) throw BusinessException.badRequest("当前订单不能取消");
        restore(order, "ORDER_CANCEL", false);
        order.setStatus("CANCELLED");
        order.setCancelledAt(LocalDateTime.now());
        orders.updateById(order);
        return view(order);
    }

    @Transactional
    public OrderDtos.View requestRefund(Long userId, Long id, String reason) {
        var order = buyer(userId, id);
        if ("REFUND_REQUESTED".equals(order.getStatus())) return view(order);
        if (!READY.contains(order.getStatus()) && !"COMPLETED".equals(order.getStatus()))
            throw BusinessException.badRequest("当前订单不能申请退款");
        order.setRefundPreviousStatus(order.getStatus());
        order.setStatus("REFUND_REQUESTED");
        order.setRefundReason(reason);
        order.setRefundAmount(order.getTotalAmount());
        order.setRefundRequestedAt(LocalDateTime.now());
        orders.updateById(order);
        return view(order);
    }

    @Transactional
    public OrderDtos.View reviewRefund(Long userId, Long id, boolean approve) {
        var order = participant(userId, id, true);
        if (!order.getSellerId().equals(userId)) throw BusinessException.forbidden("仅卖家可处理售后");
        if (approve && "REFUNDED".equals(order.getStatus())) return view(order);
        if (!"REFUND_REQUESTED".equals(order.getStatus())) throw BusinessException.badRequest("订单没有待处理的售后");
        if (approve) {
            restore(order, "ORDER_REFUND", "COMPLETED".equals(order.getRefundPreviousStatus()));
            order.setStatus("REFUNDED");
            order.setRefundedAt(LocalDateTime.now());
        } else {
            order.setStatus(order.getRefundPreviousStatus());
        }
        orders.updateById(order);
        return view(order);
    }

    @Transactional
    public OrderDtos.View remind(Long userId, Long id) {
        var order = buyer(userId, id);
        if (!READY.contains(order.getStatus())) throw BusinessException.badRequest("只有待取货订单可以提醒");
        if (order.getRemindedAt() != null && order.getRemindedAt().isAfter(LocalDateTime.now().minusMinutes(5)))
            throw BusinessException.badRequest("已发送提醒，请五分钟后重试");
        order.setRemindedAt(LocalDateTime.now());
        orders.updateById(order);
        return view(order);
    }

    private void restore(Order order, String reason, boolean completed) {
        for (var item : loadItems(order.getId())) {
            products.restoreStock(item.getProductId(), item.getQuantity());
            if (completed) products.changeSoldCount(item.getProductId(), -item.getQuantity());
            log(item.getProductId(), order.getId(), item.getQuantity(), reason);
        }
    }

    private void log(Long productId, Long orderId, int change, String reason) {
        var product = products.selectById(productId);
        var log = new InventoryLog();
        log.setProductId(productId);
        log.setOrderId(orderId);
        log.setChangeQuantity(change);
        log.setStockAfter(product == null ? 0 : product.getStock());
        log.setReason(reason);
        logs.insert(log);
    }

    private Order buyer(Long userId, Long id) {
        var order = participant(userId, id, true);
        if (!order.getBuyerId().equals(userId)) throw BusinessException.forbidden("仅买家可操作");
        return order;
    }

    private Order participant(Long userId, Long id, boolean lock) {
        var order = lock ? orders.findForUpdate(id) : orders.selectById(id);
        if (order == null) throw BusinessException.notFound("订单不存在");
        if (!order.getBuyerId().equals(userId) && !order.getSellerId().equals(userId))
            throw BusinessException.forbidden("无权查看或操作该订单");
        return order;
    }

    private List<OrderItem> loadItems(Long id) {
        return orderItems.selectList(Wrappers.<OrderItem>lambdaQuery().eq(OrderItem::getOrderId, id)
                .orderByAsc(OrderItem::getProductId));
    }

    private Map<Long, String> firstImages(List<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        images.selectList(Wrappers.<ProductImage>lambdaQuery().in(ProductImage::getProductId, ids)
                .orderByAsc(ProductImage::getSortNo)).forEach(image -> result.putIfAbsent(image.getProductId(), image.getImageUrl()));
        return result;
    }

    private OrderDtos.View view(Order order) {
        var items = loadItems(order.getId()).stream().map(item -> new OrderDtos.Item(
                item.getProductId(), item.getProductTitle(), item.getProductImage(), item.getUnitPrice(),
                item.getQuantity(), item.getSubtotal(), item.getConditionLevel(), item.getSchool(), item.getCampus(),
                item.getTradeLocation(), item.getSellerName())).toList();
        record Pickup(LocalDateTime time, String place) {}
        var pickup = jdbc.query("""
                SELECT proposed_at, location FROM pickup_appointments
                WHERE order_id=? AND status='CONFIRMED' ORDER BY updated_at DESC, id DESC LIMIT 1
                """, (rs, n) -> new Pickup(rs.getObject(1, LocalDateTime.class), rs.getString(2)), order.getId())
                .stream().findFirst().orElse(null);
        return new OrderDtos.View(order.getId(), order.getOrderNo(), order.getBuyerId(), order.getSellerId(),
                order.getTotalAmount(), order.getStatus(), order.getContactPhone(), order.getTradeLocation(),
                order.getBuyerRemark(), order.getCreatedAt(), items, order.getBuyerName(), order.getCompletedAt(),
                order.getRefundReason(), order.getRefundAmount(), order.getRefundedAt(), order.getRemindedAt(),
                pickup == null ? null : pickup.time(), pickup == null ? null : pickup.place());
    }
}
