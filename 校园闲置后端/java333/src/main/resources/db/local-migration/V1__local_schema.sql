CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(40) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(40) NOT NULL,
  phone VARCHAR(20),
  email VARCHAR(100),
  avatar_url VARCHAR(500),
  campus VARCHAR(100),
  role VARCHAR(20) NOT NULL DEFAULT 'USER',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_users_username (username),
  UNIQUE KEY uk_users_phone (phone)
);

CREATE TABLE categories (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL,
  parent_id BIGINT,
  sort_no INT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  UNIQUE KEY uk_categories_name_parent (name, parent_id)
);

CREATE TABLE products (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  seller_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  title VARCHAR(100) NOT NULL,
  description TEXT NOT NULL,
  price DECIMAL(10,2) NOT NULL,
  original_price DECIMAL(10,2),
  condition_level VARCHAR(20) NOT NULL,
  campus VARCHAR(100),
  trade_location VARCHAR(200),
  status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE',
  stock INT NOT NULL DEFAULT 1,
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_products_category_status (category_id, status),
  KEY idx_products_seller (seller_id),
  KEY idx_products_created (created_at),
  CONSTRAINT fk_products_seller FOREIGN KEY (seller_id) REFERENCES users(id),
  CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories(id),
  CONSTRAINT ck_products_price CHECK (price >= 0),
  CONSTRAINT ck_products_stock CHECK (stock >= 0)
);

CREATE TABLE product_images (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  product_id BIGINT NOT NULL,
  image_url VARCHAR(500) NOT NULL,
  sort_no INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_images_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
);

CREATE TABLE cart_items (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  quantity INT NOT NULL DEFAULT 1,
  selected TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_cart_user_product (user_id, product_id),
  CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_cart_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT ck_cart_quantity CHECK (quantity > 0)
);

CREATE TABLE orders (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no VARCHAR(32) NOT NULL,
  buyer_id BIGINT NOT NULL,
  seller_id BIGINT NOT NULL,
  total_amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT',
  contact_phone VARCHAR(20) NOT NULL,
  trade_location VARCHAR(200) NOT NULL,
  buyer_remark VARCHAR(500),
  paid_at DATETIME,
  completed_at DATETIME,
  cancelled_at DATETIME,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_orders_order_no (order_no),
  KEY idx_orders_buyer_created (buyer_id, created_at),
  KEY idx_orders_seller_created (seller_id, created_at),
  CONSTRAINT fk_orders_buyer FOREIGN KEY (buyer_id) REFERENCES users(id),
  CONSTRAINT fk_orders_seller FOREIGN KEY (seller_id) REFERENCES users(id)
);

CREATE TABLE order_items (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_title VARCHAR(100) NOT NULL,
  product_image VARCHAR(500),
  unit_price DECIMAL(10,2) NOT NULL,
  quantity INT NOT NULL,
  subtotal DECIMAL(10,2) NOT NULL,
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders(id),
  CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES products(id)
);

CREATE TABLE inventory_logs (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  product_id BIGINT NOT NULL,
  order_id BIGINT,
  change_quantity INT NOT NULL,
  stock_after INT NOT NULL,
  reason VARCHAR(30) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_inventory_product_created (product_id, created_at),
  CONSTRAINT fk_inventory_product FOREIGN KEY (product_id) REFERENCES products(id),
  CONSTRAINT fk_inventory_order FOREIGN KEY (order_id) REFERENCES orders(id)
);

INSERT INTO categories(name, parent_id, sort_no) VALUES
('数码产品', NULL, 10), ('书籍教材', NULL, 20), ('生活用品', NULL, 30),
('服饰鞋包', NULL, 40), ('运动户外', NULL, 50), ('其他', NULL, 99);

ALTER TABLE users ADD COLUMN school VARCHAR(100);
ALTER TABLE users ADD COLUMN student_id VARCHAR(30);
ALTER TABLE users ADD COLUMN major VARCHAR(100);
ALTER TABLE users ADD COLUMN grade VARCHAR(20);
ALTER TABLE users ADD COLUMN bio VARCHAR(255);

CREATE UNIQUE INDEX uk_users_school_student ON users(school, student_id);

ALTER TABLE products ADD COLUMN view_count INT NOT NULL DEFAULT 0;
ALTER TABLE products ADD COLUMN sold_count INT NOT NULL DEFAULT 0;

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

ALTER TABLE products ADD COLUMN school VARCHAR(100);
UPDATE products SET school = (SELECT school FROM users WHERE users.id = products.seller_id);
CREATE INDEX idx_products_school_campus_status ON products(school, campus, status);

UPDATE users SET campus = '新芜校区'
WHERE school = '安徽信息工程学院' AND (campus IS NULL OR campus = school);

ALTER TABLE order_items ADD COLUMN condition_level VARCHAR(20);
ALTER TABLE order_items ADD COLUMN school VARCHAR(100);
ALTER TABLE order_items ADD COLUMN campus VARCHAR(100);
ALTER TABLE order_items ADD COLUMN trade_location VARCHAR(200);
ALTER TABLE order_items ADD COLUMN seller_name VARCHAR(40);
UPDATE order_items SET condition_level = (SELECT condition_level FROM products WHERE products.id = order_items.product_id),
  school = (SELECT school FROM products WHERE products.id = order_items.product_id),
  campus = (SELECT campus FROM products WHERE products.id = order_items.product_id),
  trade_location = (SELECT trade_location FROM products WHERE products.id = order_items.product_id);

ALTER TABLE orders ADD COLUMN buyer_name VARCHAR(40);
ALTER TABLE orders ADD COLUMN refund_reason VARCHAR(500);
ALTER TABLE orders ADD COLUMN refund_amount DECIMAL(10,2);
ALTER TABLE orders ADD COLUMN refund_previous_status VARCHAR(20);
ALTER TABLE orders ADD COLUMN refund_requested_at DATETIME;
ALTER TABLE orders ADD COLUMN refunded_at DATETIME;
ALTER TABLE orders ADD COLUMN reminded_at DATETIME;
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
