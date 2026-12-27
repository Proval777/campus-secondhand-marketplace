package com.campus.market.service;

import com.campus.market.common.BusinessException;
import com.campus.market.dto.WantDtos;
import com.campus.market.entity.User;
import com.campus.market.mapper.CategoryMapper;
import com.campus.market.mapper.ProductMapper;
import com.campus.market.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WantService {
    private static final int PAGE_SIZE = 18;
    private static final String MATCH = """
            p.school=w.school AND p.campus=w.campus AND p.category_id=w.category_id
            AND p.seller_id<>w.requester_id AND p.price<=w.max_budget
            AND p.deleted=0 AND p.status='ON_SALE' AND p.stock>0
            AND (LOCATE(LOWER(w.keyword), LOWER(p.title))>0 OR LOCATE(LOWER(w.keyword), LOWER(p.description))>0)
            """;
    private static final String HAS_NEW = "EXISTS (SELECT 1 FROM products p WHERE p.id>w.seen_product_id AND " + MATCH + ")";
    private final JdbcTemplate jdbc;
    private final UserMapper users;
    private final CategoryMapper categories;
    private final ProductMapper products;
    private final ChatService chat;

    private record Row(long requester, long category, String school, String campus, String title,
                       BigDecimal budget, String status) {}

    private User user(long userId) {
        var user = users.selectById(userId);
        if (user == null || user.getSchool() == null || user.getCampus() == null
                || user.getSchool().isBlank() || user.getCampus().isBlank())
            throw BusinessException.badRequest("请先在资料中选择学校和校区");
        return user;
    }

    private Row row(long wantId, boolean lock) {
        return jdbc.query("SELECT * FROM want_posts WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                (rs, n) -> new Row(rs.getLong("requester_id"), rs.getLong("category_id"), rs.getString("school"),
                        rs.getString("campus"), rs.getString("title"), rs.getBigDecimal("max_budget"), rs.getString("status")), wantId)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("求购已不存在"));
    }

    private void requireOwner(long userId, Row row) {
        if (row.requester() != userId) throw BusinessException.forbidden("仅发布者可以管理该求购");
    }

    public WantDtos.Feed list(long userId, boolean mine, int page) {
        var user = user(userId);
        String sql = """
                SELECT w.*, c.name category, u.nickname, (SELECT COUNT(*) FROM want_offers o WHERE o.want_id=w.id) AS offers,
                """ + (mine ? "(w.status='OPEN' AND " + HAS_NEW + ")" : "FALSE") + """
                 AS has_new FROM want_posts w JOIN categories c ON c.id=w.category_id JOIN users u ON u.id=w.requester_id
                WHERE
                """ + (mine ? "w.requester_id=?" : "w.school=? AND w.campus=? AND w.status='OPEN' AND u.deleted=0") +
                " ORDER BY w.id DESC LIMIT ? OFFSET ?";
        long offset = (Math.max(1L, page) - 1) * PAGE_SIZE;
        Object[] params = mine ? new Object[]{userId, PAGE_SIZE + 1, offset}
                : new Object[]{user.getSchool(), user.getCampus(), PAGE_SIZE + 1, offset};
        var posts = jdbc.query(sql, (rs, n) -> new WantDtos.Post(rs.getLong("id"), rs.getString("title"),
                rs.getString("keyword"), rs.getString("detail"), rs.getLong("category_id"), rs.getString("category"),
                rs.getBigDecimal("max_budget"), rs.getString("status"), rs.getString("school"), rs.getString("campus"),
                rs.getString("nickname"), rs.getLong("requester_id") == userId, rs.getLong("offers"), rs.getBoolean("has_new"),
                rs.getTimestamp("created_at").toLocalDateTime()), params);
        return new WantDtos.Feed(List.copyOf(posts.subList(0, Math.min(posts.size(), PAGE_SIZE))), posts.size() > PAGE_SIZE);
    }

    @Transactional
    public long create(long userId, WantDtos.Create request) {
        var user = user(userId);
        var category = categories.selectById(request.categoryId());
        if (category == null || !Boolean.TRUE.equals(category.getEnabled()))
            throw BusinessException.badRequest("请选择有效的商品分类");
        var keyword = request.keyword().strip();
        if (keyword.length() < 2) throw BusinessException.badRequest("匹配关键词至少 2 个字");
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO want_posts(requester_id, category_id, school, campus, title, keyword, detail, max_budget)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, new String[]{"id"});
            statement.setLong(1, userId);
            statement.setLong(2, category.getId());
            statement.setString(3, user.getSchool());
            statement.setString(4, user.getCampus());
            statement.setString(5, request.title().strip());
            statement.setString(6, keyword);
            statement.setString(7, request.detail() == null ? "" : request.detail().strip());
            statement.setBigDecimal(8, request.budget());
            return statement;
        }, key);
        return java.util.Objects.requireNonNull(key.getKey()).longValue();
    }

    public long unread(long userId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM want_posts w WHERE w.requester_id=? AND w.status='OPEN' AND " + HAS_NEW,
                Long.class, userId);
    }

    public List<WantDtos.Match> matches(long userId, long id) {
        var want = row(id, false);
        requireOwner(userId, want);
        if (!"OPEN".equals(want.status())) return List.of();
        return jdbc.query("""
                SELECT p.id,p.title,p.price,p.condition_level,p.trade_location,(p.id>w.seen_product_id) AS is_new,
                (SELECT image_url FROM product_images WHERE product_id=p.id ORDER BY sort_no,id LIMIT 1) AS image
                FROM want_posts w JOIN products p ON
                """ + MATCH + " WHERE w.id=? ORDER BY p.id DESC LIMIT 50",
                (rs, n) -> new WantDtos.Match(rs.getLong("id"), rs.getString("title"), rs.getBigDecimal("price"),
                        rs.getString("condition_level"), rs.getString("image"), rs.getString("trade_location"), rs.getBoolean("is_new")), id);
    }

    @Transactional
    public void seen(long userId, long id, long throughProductId) {
        requireOwner(userId, row(id, true));
        jdbc.update("UPDATE want_posts SET seen_product_id=GREATEST(seen_product_id,?) WHERE id=?", throughProductId, id);
    }

    @Transactional
    public void close(long userId, long id) {
        requireOwner(userId, row(id, true));
        jdbc.update("UPDATE want_posts SET status='CLOSED' WHERE id=?", id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WantDtos.OfferResult offer(long sellerId, long id, WantDtos.Offer request) {
        var want = row(id, true);
        var seller = user(sellerId);
        if (!want.school().equals(seller.getSchool()) || !want.campus().equals(seller.getCampus()))
            throw BusinessException.forbidden("只能回应同校区的求购");
        if (sellerId == want.requester()) throw BusinessException.badRequest("不能回应自己的求购");
        var product = products.selectById(request.productId());
        if (product == null || product.getSellerId() != sellerId)
            throw BusinessException.forbidden("只能使用自己发布的商品回应");
        var previous = jdbc.query("SELECT conversation_id FROM want_offers WHERE want_id=? AND product_id=?",
                (rs,n) -> rs.getLong(1), id, product.getId()).stream().findFirst();
        if (previous.isPresent()) return new WantDtos.OfferResult(previous.get());
        if (!"OPEN".equals(want.status())) throw BusinessException.badRequest("这个求购已经结束");
        if (!"ON_SALE".equals(product.getStatus()) || product.getStock() <= 0
                || !want.school().equals(product.getSchool()) || !want.campus().equals(product.getCampus())
                || want.category() != product.getCategoryId() || product.getPrice().compareTo(want.budget()) > 0)
            throw BusinessException.badRequest("请选择同校区、同分类且价格符合预算的在售商品");
        String note = request.message() == null ? "" : request.message().strip();
        long conversationId = chat.recommendToRequester(sellerId, want.requester(), product.getId(), want.title(), note);
        jdbc.update("INSERT INTO want_offers(want_id,product_id,conversation_id) VALUES(?,?,?)", id, product.getId(), conversationId);
        return new WantDtos.OfferResult(conversationId);
    }
}
