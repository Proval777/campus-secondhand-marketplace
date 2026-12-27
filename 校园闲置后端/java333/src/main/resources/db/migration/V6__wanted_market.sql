CREATE TABLE want_posts (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  requester_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  school VARCHAR(100) NOT NULL,
  campus VARCHAR(100) NOT NULL,
  title VARCHAR(100) NOT NULL,
  keyword VARCHAR(60) NOT NULL,
  detail VARCHAR(500) NOT NULL,
  max_budget DECIMAL(10,2) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  seen_product_id BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_want_requester FOREIGN KEY (requester_id) REFERENCES users(id),
  CONSTRAINT fk_want_category FOREIGN KEY (category_id) REFERENCES categories(id)
);
CREATE INDEX idx_wants_campus ON want_posts(school,campus,status,id);
CREATE INDEX idx_wants_requester ON want_posts(requester_id,id);
CREATE TABLE want_offers (
  want_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  PRIMARY KEY (want_id,product_id),
  CONSTRAINT fk_offer_want FOREIGN KEY (want_id) REFERENCES want_posts(id),
  CONSTRAINT fk_offer_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_offer_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id)
);
ALTER TABLE chat_messages ADD COLUMN target_id BIGINT;
