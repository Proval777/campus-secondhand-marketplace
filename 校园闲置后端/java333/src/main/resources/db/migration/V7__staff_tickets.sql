ALTER TABLE support_tickets ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE support_tickets ADD COLUMN resolved_at DATETIME;
ALTER TABLE support_tickets ADD COLUMN handled_by VARCHAR(80);
UPDATE support_tickets SET updated_at=created_at;
CREATE INDEX idx_ticket_status_updated ON support_tickets(status,updated_at,id);
CREATE INDEX idx_ticket_conversation ON support_tickets(conversation_id,id);
CREATE INDEX idx_message_ticket ON chat_messages(conversation_id,target_id,id);

UPDATE chat_messages
SET action='TICKET_USER', target_id=(
  SELECT MAX(t.id) FROM support_tickets t
  WHERE t.conversation_id=chat_messages.conversation_id AND t.user_id=chat_messages.sender_id
    AND t.created_at<=chat_messages.created_at
)
WHERE action IS NULL AND content LIKE '补充问题记录：%'
  AND EXISTS (
    SELECT 1 FROM support_tickets t
    WHERE t.conversation_id=chat_messages.conversation_id AND t.user_id=chat_messages.sender_id
      AND t.created_at<=chat_messages.created_at
  );
