-- 注册不收集邮箱：email 改为可空，注册用户 email 为 NULL。
-- uk_email 唯一索引保留；MySQL InnoDB 唯一索引允许多个 NULL。
ALTER TABLE user_account MODIFY email VARCHAR(128) NULL;

CREATE TABLE register_audit (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username   VARCHAR(64)     NULL,
  outcome    VARCHAR(32)     NOT NULL,
  ip         VARCHAR(45)     NULL,
  user_agent VARCHAR(255)    NULL,
  created_at DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_username_time (username, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
