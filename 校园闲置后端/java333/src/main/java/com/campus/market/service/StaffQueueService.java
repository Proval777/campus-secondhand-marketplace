package com.campus.market.service;

import com.campus.market.common.BusinessException;
import com.campus.market.dto.StaffDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StaffQueueService {
    private static final int PAGE_SIZE = 20;
    private static final Set<String> STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "ALL");
    private static final String BASE = """
            SELECT t.*,u.nickname,u.school,u.campus FROM support_tickets t JOIN users u ON u.id=t.user_id
            """;
    private final JdbcTemplate jdbc;
    private final ChatService chat;

    private final RowMapper<StaffDtos.Ticket> ticketRow = (rs, n) -> new StaffDtos.Ticket(
            rs.getLong("id"), rs.getString("status"), rs.getString("school"), rs.getString("campus"),
            rs.getString("nickname"), rs.getString("reason"), rs.getString("handled_by"),
            rs.getObject("created_at", LocalDateTime.class), rs.getObject("updated_at", LocalDateTime.class),
            rs.getObject("resolved_at", LocalDateTime.class));

    public StaffDtos.Queue list(String status, int page) {
        if (!STATUSES.contains(status)) throw BusinessException.badRequest("无效的工单筛选");
        long offset = (Math.max(1L, page) - 1) * PAGE_SIZE;
        boolean all = "ALL".equals(status);
        String sql = BASE + (all ? "" : " WHERE t.status=?") + " ORDER BY t.updated_at DESC,t.id DESC LIMIT ? OFFSET ?";
        var tickets = jdbc.query(sql, ticketRow,
                all ? new Object[]{PAGE_SIZE + 1, offset} : new Object[]{status, PAGE_SIZE + 1, offset});
        return new StaffDtos.Queue(List.copyOf(tickets.subList(0, Math.min(tickets.size(), PAGE_SIZE))), tickets.size() > PAGE_SIZE);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StaffDtos.Detail detail(long id) {
        var ticket = jdbc.query(BASE + " WHERE t.id=?", ticketRow, id).stream().findFirst().orElseThrow(this::missing);
        var messages = jdbc.query("""
                SELECT * FROM (
                    SELECT m.id,m.action,m.content,m.created_at
                    FROM chat_messages m JOIN support_tickets t ON t.id=m.target_id
                    AND t.conversation_id=m.conversation_id
                    WHERE t.id=? AND m.action IN ('TICKET_USER','STAFF_EVENT','STAFF_REPLY')
                    ORDER BY m.id DESC LIMIT 200
                ) recent ORDER BY id
                """, (rs, n) -> new StaffDtos.Entry(rs.getLong("id"), rs.getString("action"),
                rs.getString("content"), rs.getObject("created_at", LocalDateTime.class)), id);
        return new StaffDtos.Detail(ticket, messages);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffDtos.Detail begin(long id, String actor) {
        long conversationId = lockConversation(id);
        var status = lockedStatus(id);
        if ("OPEN".equals(status)) {
            jdbc.update("UPDATE support_tickets SET status='IN_PROGRESS',handled_by=?,updated_at=CURRENT_TIMESTAMP WHERE id=?", actor, id);
            chat.staffTicketMessage(conversationId, id, "工单 SG-" + id + " 已开始人工处理。", true);
        } else if (!"IN_PROGRESS".equals(status)) throw BusinessException.badRequest("已结单的工单无法重新受理");
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffDtos.Detail reply(long id, String actor, String note) {
        long conversationId = lockConversation(id);
        requireInProgress(id);
        jdbc.update("UPDATE support_tickets SET handled_by=?,updated_at=CURRENT_TIMESTAMP WHERE id=?", actor, id);
        chat.staffTicketMessage(conversationId, id, note.strip(), false);
        return detail(id);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffDtos.Detail resolve(long id, String actor, String note) {
        long conversationId = lockConversation(id);
        String status = lockedStatus(id);
        if ("RESOLVED".equals(status)) return detail(id);
        if (!"IN_PROGRESS".equals(status)) throw BusinessException.badRequest("请先受理工单");
        jdbc.update("""
                UPDATE support_tickets SET status='RESOLVED',handled_by=?,resolved_at=CURRENT_TIMESTAMP,
                updated_at=CURRENT_TIMESTAMP WHERE id=?
                """, actor, id);
        chat.staffTicketMessage(conversationId, id, note.strip(), false);
        chat.staffTicketMessage(conversationId, id, "工单 SG-" + id + " 已结单。如果问题仍未解决，可以提交新工单。", true);
        return detail(id);
    }

    private long lockConversation(long id) {
        Long conversationId = jdbc.query("SELECT conversation_id FROM support_tickets WHERE id=?",
                (rs,n) -> rs.getLong(1), id).stream().findFirst().orElseThrow(this::missing);
        jdbc.queryForObject("SELECT id FROM conversations WHERE id=? FOR UPDATE", Long.class, conversationId);
        return conversationId;
    }

    private String lockedStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM support_tickets WHERE id=? FOR UPDATE", String.class, id);
    }

    private void requireInProgress(long id) {
        if (!"IN_PROGRESS".equals(lockedStatus(id))) throw BusinessException.badRequest("仅处理中的工单可回复");
    }

    private BusinessException missing() {
        return BusinessException.notFound("工单不存在");
    }
}
