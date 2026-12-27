CREATE TABLE pickup_appointments (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  order_id BIGINT,
  proposed_by BIGINT NOT NULL,
  proposed_at DATETIME NOT NULL,
  location VARCHAR(200) NOT NULL,
  note VARCHAR(500),
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_appointment_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id),
  CONSTRAINT fk_appointment_order FOREIGN KEY (order_id) REFERENCES orders(id),
  CONSTRAINT fk_appointment_user FOREIGN KEY (proposed_by) REFERENCES users(id)
);
CREATE INDEX idx_appointment_order ON pickup_appointments(order_id, created_at);
CREATE INDEX idx_appointment_conversation ON pickup_appointments(conversation_id, created_at);
ALTER TABLE chat_messages ADD COLUMN appointment_id BIGINT;
ALTER TABLE chat_messages ADD CONSTRAINT fk_message_appointment FOREIGN KEY (appointment_id) REFERENCES pickup_appointments(id);
ALTER TABLE products ADD COLUMN defects VARCHAR(400);
ALTER TABLE products ADD COLUMN accessories VARCHAR(400);
