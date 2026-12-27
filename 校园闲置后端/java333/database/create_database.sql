CREATE DATABASE IF NOT EXISTS campus_market
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'campus_app'@'localhost' IDENTIFIED BY 'campus_app_123';
GRANT ALL PRIVILEGES ON campus_market.* TO 'campus_app'@'localhost';
FLUSH PRIVILEGES;
