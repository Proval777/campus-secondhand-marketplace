ALTER TABLE products ADD COLUMN school VARCHAR(100);
UPDATE products SET school = (SELECT school FROM users WHERE users.id = products.seller_id);
CREATE INDEX idx_products_school_campus_status ON products(school, campus, status);

UPDATE users SET campus = '新芜校区'
WHERE school = '安徽信息工程学院' AND (campus IS NULL OR campus = school);

ALTER TABLE order_items
  ADD COLUMN condition_level VARCHAR(20),
  ADD COLUMN school VARCHAR(100),
  ADD COLUMN campus VARCHAR(100),
  ADD COLUMN trade_location VARCHAR(200),
  ADD COLUMN seller_name VARCHAR(40);
UPDATE order_items SET condition_level = (SELECT condition_level FROM products WHERE products.id = order_items.product_id),
  school = (SELECT school FROM products WHERE products.id = order_items.product_id),
  campus = (SELECT campus FROM products WHERE products.id = order_items.product_id),
  trade_location = (SELECT trade_location FROM products WHERE products.id = order_items.product_id);

ALTER TABLE orders
  ADD COLUMN buyer_name VARCHAR(40),
  ADD COLUMN refund_reason VARCHAR(500),
  ADD COLUMN refund_amount DECIMAL(10,2),
  ADD COLUMN refund_previous_status VARCHAR(20),
  ADD COLUMN refund_requested_at DATETIME,
  ADD COLUMN refunded_at DATETIME,
  ADD COLUMN reminded_at DATETIME;
UPDATE orders SET buyer_name = (SELECT nickname FROM users WHERE users.id = orders.buyer_id);
UPDATE orders SET status = 'READY_FOR_PICKUP' WHERE status = 'PAID';
UPDATE categories SET name = '数码电子' WHERE name = '数码产品';
UPDATE categories SET name = '校园服务' WHERE name = '其他';

CREATE TABLE uploaded_files (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  url VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_uploaded_url (url),
  CONSTRAINT fk_upload_user FOREIGN KEY (user_id) REFERENCES users(id)
);
