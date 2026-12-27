CREATE TABLE conversations (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  scope_key VARCHAR(120) NOT NULL UNIQUE,
  kind VARCHAR(20) NOT NULL,
  product_id BIGINT,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT,
  buyer_read_id BIGINT NOT NULL DEFAULT 0,
  seller_read_id BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_conversation_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_conversation_buyer FOREIGN KEY (buyer_id) REFERENCES users(id),
  CONSTRAINT fk_conversation_seller FOREIGN KEY (seller_id) REFERENCES users(id)
);
CREATE INDEX idx_conversation_buyer ON conversations(buyer_id, updated_at);
CREATE INDEX idx_conversation_seller ON conversations(seller_id, updated_at);
CREATE TABLE chat_messages (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  sender_id BIGINT,
  content VARCHAR(2000) NOT NULL,
  action VARCHAR(30),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id)
);
CREATE INDEX idx_messages_conversation ON chat_messages(conversation_id, id);
CREATE TABLE support_tickets (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  reason VARCHAR(1000) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_ticket_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id)
);
