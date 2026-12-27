ALTER TABLE users
  ADD COLUMN school VARCHAR(100),
  ADD COLUMN student_id VARCHAR(30),
  ADD COLUMN major VARCHAR(100),
  ADD COLUMN grade VARCHAR(20),
  ADD COLUMN bio VARCHAR(255);

CREATE UNIQUE INDEX uk_users_school_student ON users(school, student_id);

ALTER TABLE products
  ADD COLUMN view_count INT NOT NULL DEFAULT 0,
  ADD COLUMN sold_count INT NOT NULL DEFAULT 0;

CREATE TABLE favorites (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_favorites_user_product (user_id, product_id),
  KEY idx_favorites_user_created (user_id, created_at),
  CONSTRAINT fk_favorites_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_favorites_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
);
