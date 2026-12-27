package com.campus.market.service;

import com.campus.market.common.BusinessException;
import com.campus.market.dto.ChatDtos;
import com.campus.market.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final JdbcTemplate jdbc;
    private final ProductMapper products;
    private final SupportAssistant assistant;
    private final SupportLanguageModel languageModel;
    private final OrderService orders;
    private final TransactionTemplate transactions;
    private static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");
    private record Row(long id, String kind, Long productId, long buyerId, Long sellerId) {}
    private long insert(String sql, Object... values) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            return statement;
        }, keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }
    private Row row(long id, long userId) {
        return row(id, userId, false);
    }
    private Row row(long id, long userId, boolean lock) {
        var rows = jdbc.query("SELECT id,kind,product_id,buyer_id,seller_id FROM conversations WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                (r, n) -> new Row(r.getLong(1), r.getString(2), r.getObject(3, Long.class), r.getLong(4), r.getObject(5, Long.class)), id);
        if (rows.isEmpty()) throw BusinessException.notFound("会话不存在");
        var row = rows.get(0);
        if (row.buyerId() != userId && !Objects.equals(row.sellerId(), userId))
            throw BusinessException.forbidden("无权访问该会话");
        return row;
    }
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ChatDtos.Conversation open(long userId, ChatDtos.Open request) {
        Long seller = null;
        if (request.productId() != null) {
            var product = products.selectById(request.productId());
            if (product == null) throw BusinessException.notFound("商品不存在");
            seller = product.getSellerId();
            if ("MERCHANT".equals(request.kind()) && seller == userId)
                throw BusinessException.badRequest("这是你发布的商品，请在消息中心查看买家咨询");
        } else if ("MERCHANT".equals(request.kind())) throw BusinessException.badRequest("请选择要咨询的商品");
        String key = request.kind() + ":" + userId + ":" + Objects.toString(request.productId(), "0");
        Long id = jdbc.query("SELECT id FROM conversations WHERE scope_key=?", (r, n) -> r.getLong(1), key).stream().findFirst().orElse(null);
        if (id == null) {
            if (request.productId() != null) {
                var product = products.selectById(request.productId());
                if (!product.getSellerId().equals(userId) && !"ON_SALE".equals(product.getStatus())) {
                    Long orderCount = jdbc.queryForObject("SELECT COUNT(*) FROM orders o JOIN order_items i ON i.order_id=o.id WHERE o.buyer_id=? AND i.product_id=?", Long.class, userId, product.getId());
                    Long priorChats = jdbc.queryForObject("SELECT COUNT(*) FROM conversations WHERE buyer_id=? AND product_id=?", Long.class, userId, product.getId());
                    if (orderCount == 0 && priorChats == 0) throw BusinessException.forbidden("该商品已下架或售罄，只有卖家、原咨询者或订单买家可继续咨询");
                }
            }
            try {
                id = insert("INSERT INTO conversations(scope_key,kind,product_id,buyer_id,seller_id) VALUES(?,?,?,?,?)",
                        key, request.kind(), request.productId(), userId, "MERCHANT".equals(request.kind()) ? seller : null);
                if ("SUPPORT".equals(request.kind())) add(id, null,
                        "你好，我是拾光集虚拟客服。可以问我商品、发布、账号、订单或售后问题。涉及订单请选择对应订单；需要人工协助时，可以提交工单并在这里查看进度。", null);
            } catch (DuplicateKeyException race) {
                id = jdbc.queryForObject("SELECT id FROM conversations WHERE scope_key=?", Long.class, key);
            }
        }
        return view(row(id, userId), userId);
    }
    public List<ChatDtos.Conversation> list(long userId) {
        return jdbc.query("SELECT id,kind,product_id,buyer_id,seller_id FROM conversations WHERE buyer_id=? OR seller_id=? ORDER BY updated_at DESC,id DESC",
                (r, n) -> new Row(r.getLong(1), r.getString(2), r.getObject(3, Long.class), r.getLong(4), r.getObject(5, Long.class)), userId, userId)
                .stream().map(r -> view(r, userId)).toList();
    }
    private ChatDtos.ProductInfo product(Long id) {
        if (id == null) return null;
        return jdbc.query("SELECT p.*, (SELECT image_url FROM product_images WHERE product_id=p.id ORDER BY sort_no,id LIMIT 1) AS image FROM products p WHERE p.id=?",
                (r,n) -> new ChatDtos.ProductInfo(r.getLong("id"), r.getString("title"), r.getString("description"), r.getBigDecimal("price"),
                        r.getString("condition_level"), r.getString("campus") + " · " + r.getString("trade_location"),
                        r.getInt("deleted") == 1 ? "已删除" : r.getString("status"), r.getInt("stock"), r.getString("image")), id).stream().findFirst().orElse(null);
    }
    private ChatDtos.Conversation view(Row row, long userId) {
        String name = "拾光集虚拟客服";
        if ("MERCHANT".equals(row.kind())) {
            long peer = row.buyerId() == userId ? row.sellerId() : row.buyerId();
            name = jdbc.queryForObject("SELECT nickname FROM users WHERE id=?", String.class, peer);
        }
        String readColumn = row.buyerId() == userId ? "buyer_read_id" : "seller_read_id";
        Long unread = jdbc.queryForObject("SELECT COUNT(*) FROM chat_messages m JOIN conversations c ON c.id=m.conversation_id WHERE c.id=? AND m.id>c."
                + readColumn + " AND (m.sender_id IS NULL OR m.sender_id<>?)", Long.class, row.id(), userId);
        String last = jdbc.query("SELECT content FROM chat_messages WHERE conversation_id=? ORDER BY id DESC LIMIT 1",
                (r,n) -> r.getString(1), row.id()).stream().findFirst().orElse("还没有消息，问问商品的具体情况吧");
        LocalDateTime updated = jdbc.queryForObject("SELECT updated_at FROM conversations WHERE id=?", LocalDateTime.class, row.id());
        return new ChatDtos.Conversation(row.id(), row.kind(), name, product(row.productId()),
                row.buyerId(), row.sellerId(), last, unread, updated, supportsModel(row));
    }
    private boolean supportsModel(Row conversation) {
        return languageModel.enabled() && "SUPPORT".equals(conversation.kind()) && conversation.productId() == null;
    }
    @Transactional
    public ChatDtos.ThreadView messages(long userId, long id, long after) {
        var row = row(id, userId);
        String messageSql = after > 0
                ? "SELECT m.*,a.status AS appointment_status,a.proposed_at,a.location,a.note,a.order_id FROM chat_messages m LEFT JOIN pickup_appointments a ON a.id=m.appointment_id WHERE m.conversation_id=? AND m.id>? ORDER BY m.id LIMIT 200"
                : "SELECT recent.*,a.status AS appointment_status,a.proposed_at,a.location,a.note,a.order_id FROM (SELECT * FROM chat_messages WHERE conversation_id=? AND id>? ORDER BY id DESC LIMIT 200) recent LEFT JOIN pickup_appointments a ON a.id=recent.appointment_id ORDER BY recent.id";
        var messages = jdbc.query(messageSql, (r,n) -> {
            var proposed = r.getTimestamp("proposed_at");
            return new ChatDtos.Message(r.getLong("id"), r.getObject("sender_id", Long.class), r.getString("content"),
                    r.getString("action"), r.getObject("appointment_id",Long.class), r.getString("appointment_status"),
                    proposed == null ? null : proposed.toLocalDateTime(), r.getString("location"), r.getString("note"), r.getObject("order_id",Long.class),
                    r.getObject("target_id", Long.class), r.getTimestamp("created_at").toLocalDateTime(),
                    r.getBoolean("model_generated"));
        }, id, Math.max(0, after));
        if (!messages.isEmpty()) jdbc.update("UPDATE conversations SET " + (row.buyerId() == userId ? "buyer_read_id" : "seller_read_id")
                + "=GREATEST(" + (row.buyerId() == userId ? "buyer_read_id" : "seller_read_id") + ",?) WHERE id=?", messages.get(messages.size()-1).id(), id);
        var ticket = "SUPPORT".equals(row.kind()) ? latestTicket(id) : null;
        return new ChatDtos.ThreadView(view(row, userId), messages, ticket);
    }
    private ChatDtos.TicketProgress latestTicket(long conversationId) {
        return jdbc.query("SELECT id,status,updated_at FROM support_tickets WHERE conversation_id=? ORDER BY id DESC LIMIT 1",
                (rs,n) -> new ChatDtos.TicketProgress(rs.getLong("id"), rs.getString("status"), rs.getTimestamp("updated_at").toLocalDateTime()),
                conversationId).stream().findFirst().orElse(null);
    }
    private ChatDtos.TicketProgress activeTicket(long conversationId) {
        var ticket = latestTicket(conversationId);
        return ticket != null && !"RESOLVED".equals(ticket.status()) ? ticket : null;
    }
    private void addTicketSupplement(long conversationId, long userId, long ticketId, String content) {
        add(conversationId, userId, content, "TICKET_USER", null, ticketId);
        jdbc.update("UPDATE support_tickets SET updated_at=CURRENT_TIMESTAMP WHERE id=?", ticketId);
    }
    void staffTicketMessage(long conversationId, long ticketId, String content, boolean statusEvent) {
        add(conversationId, null, content, statusEvent ? "STAFF_EVENT" : "STAFF_REPLY", null, ticketId);
    }
    private void add(long id, Long sender, String content, String action) {
        add(id, sender, content, action, null);
    }
    private void add(long id, Long sender, String content, String action, Long appointmentId) {
        add(id, sender, content, action, appointmentId, null);
    }
    private void add(long id, Long sender, String content, String action, Long appointmentId, Long targetId) {
        add(id, sender, content, action, appointmentId, targetId, false);
    }
    private void add(long id, Long sender, String content, String action, Long appointmentId, Long targetId,
                     boolean modelGenerated) {
        insert("INSERT INTO chat_messages(conversation_id,sender_id,content,action,appointment_id,target_id,model_generated) VALUES(?,?,?,?,?,?,?)",
                id, sender, content, action, appointmentId, targetId, modelGenerated);
        jdbc.update("UPDATE conversations SET updated_at=CURRENT_TIMESTAMP WHERE id=?", id);
    }
    long recommendToRequester(long sellerId, long requesterId, long productId, String wantTitle, String note) {
        long conversationId = open(requesterId, new ChatDtos.Open("MERCHANT", productId)).id();
        var conversation = row(conversationId, sellerId, true);
        if (!Objects.equals(conversation.sellerId(), sellerId))
            throw BusinessException.forbidden("仅商品卖家可以推荐该商品");
        add(conversationId, sellerId, "回应求购「" + wantTitle + "」，推荐了这件商品。" +
                (note.isEmpty() ? "" : "\n" + note), null);
        return conversationId;
    }
    public ChatDtos.ThreadView send(long userId, long id, ChatDtos.Send request) {
        var conversation = row(id, userId);
        String question = request.content().strip();
        String generated = generateReply(conversation, question, request.orderId());
        return transactions.execute(status -> saveExchange(userId, id, question, request.orderId(), generated));
    }
    private String generateReply(Row conversation, String question, Long orderId) {
        if (!supportsModel(conversation) || orderId != null || assistant.usesLocalAnswer(question)
                || activeTicket(conversation.id()) != null) {
            return null;
        }
        var recentAnswers = jdbc.query("""
                SELECT content FROM chat_messages
                WHERE conversation_id=? AND model_generated=TRUE
                ORDER BY id DESC LIMIT 3
                """, (rs, n) -> rs.getString("content"), conversation.id());
        Collections.reverse(recentAnswers);
        return languageModel.reply(question, recentAnswers);
    }
    private ChatDtos.ThreadView saveExchange(long userId, long id, String question, Long orderId, String generated) {
        // The network call runs outside the transaction. Recheck the ticket after locking the conversation.
        // Acquire a current read before any snapshot read (also under MySQL REPEATABLE READ).
        var row = row(id, userId, true);
        if ("SUPPORT".equals(row.kind())) {
            var active = activeTicket(id);
            if (active != null) {
                addTicketSupplement(id, userId, active.id(), question);
            } else {
                var answer = assistant.answer(userId, question, product(row.productId()), orderId);
                add(id, userId, question, null);
                add(id, null, generated == null ? answer.content() : generated,
                        answer.action(), null, answer.targetId(), generated != null);
            }
        } else add(id, userId, question, null);
        return messages(userId, id, 0);
    }
    @Transactional
    public ChatDtos.ThreadView ticket(long userId, long id, String reason) {
        var row = row(id, userId, true);
        if (!"SUPPORT".equals(row.kind())) throw BusinessException.badRequest("请在虚拟客服中提交问题");
        var existing = activeTicket(id);
        if (existing != null) {
            addTicketSupplement(id, userId, existing.id(), reason.strip());
        } else {
            long ticket = insert("INSERT INTO support_tickets(conversation_id,user_id,reason) VALUES(?,?,?)",
                    id, userId, reason.strip());
            addTicketSupplement(id, userId, ticket, reason.strip());
            add(id, null, "已提交工单 SG-" + ticket + "，等待人工处理。客服回复和状态会显示在这里。你可以继续补充情况。", "TICKET_STATUS", null, ticket);
        }
        return messages(userId, id, 0);
    }

    @Transactional
    public ChatDtos.ThreadView proposeAppointment(long userId, long conversationId, ChatDtos.AppointmentCreate request) {
        var conversation = row(conversationId, userId, true);
        if (!"MERCHANT".equals(conversation.kind())) throw BusinessException.badRequest("面交邀约需要在商品咨询会话中发起");
        var now = LocalDateTime.now(CAMPUS_ZONE);
        if (request.proposedAt().isBefore(now.plusMinutes(10)) || request.proposedAt().isAfter(now.plusDays(30)))
            throw BusinessException.badRequest("请预约 10 分钟后至 30 天内的时间");
        if (request.orderId() != null) orders.validatePickupAppointment(userId, request.orderId(),
                conversation.buyerId(), conversation.sellerId(), conversation.productId());
        Long pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pickup_appointments WHERE conversation_id=? AND status='PENDING' AND proposed_at>?
                """, Long.class, conversationId, now);
        if (pending > 0) throw BusinessException.badRequest("当前会话已有待确认邀约，请先处理它");
        long id = insert("INSERT INTO pickup_appointments(conversation_id,order_id,proposed_by,proposed_at,location,note) VALUES(?,?,?,?,?,?)",
                conversationId, request.orderId(), userId, request.proposedAt(), request.location().trim(), request.note() == null ? "" : request.note().trim());
        add(conversationId, userId, "发起了面交邀约", "APPOINTMENT", id);
        return messages(userId, conversationId, 0);
    }

    @Transactional
    public ChatDtos.ThreadView respondAppointment(long userId, long conversationId, long appointmentId, String status) {
        var conversation = row(conversationId, userId, true);
        var appt = jdbc.query("SELECT * FROM pickup_appointments WHERE id=? AND conversation_id=?",
                (r,n) -> new ChatDtos.Appointment(r.getLong("id"), r.getLong("conversation_id"), r.getObject("order_id",Long.class),
                        r.getLong("proposed_by"), r.getTimestamp("proposed_at").toLocalDateTime(), r.getString("location"), r.getString("note"),
                        r.getString("status"), r.getTimestamp("created_at").toLocalDateTime(), r.getTimestamp("updated_at").toLocalDateTime()), appointmentId, conversationId)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("面交邀约不存在"));
        if (!"PENDING".equals(appt.status())) throw BusinessException.badRequest("该邀约已处理");
        if ("CANCELLED".equals(status)) {
            if (appt.proposedBy() != userId) throw BusinessException.forbidden("只有邀约发起人可以取消");
        } else if (appt.proposedBy() == userId) throw BusinessException.forbidden("请由对方确认或拒绝该邀约");
        if ("CONFIRMED".equals(status)) {
            if (!appt.proposedAt().isAfter(LocalDateTime.now(CAMPUS_ZONE)))
                throw BusinessException.badRequest("这个时间已过，请重新发起邀约");
            if (appt.orderId() != null) orders.validatePickupAppointment(userId, appt.orderId(),
                    conversation.buyerId(), conversation.sellerId(), conversation.productId());
        }
        jdbc.update("UPDATE pickup_appointments SET status=?,updated_at=CURRENT_TIMESTAMP WHERE id=?", status, appointmentId);
        add(conversationId, userId, switch(status) { case "CONFIRMED" -> "确认了面交邀约"; case "REJECTED" -> "拒绝了面交邀约"; default -> "取消了面交邀约"; }, "APPOINTMENT_UPDATE", appointmentId);
        return messages(userId, conversationId, 0);
    }
}
