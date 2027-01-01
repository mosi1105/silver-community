-- ============================================================
-- 智慧社区 · 公共基础服务：用户登录（sys_user / sys_user_token）
-- 说明：
--   1. 所有子系统共用一套登录账号，不按子系统重复建用户表。
--   2. role 使用中文角色名：居民 / 社区工作人员 / 社区管理员 / 卫生服务站 / 食堂运营人员 / 配送员。
--   3. archive_id / doctor_id / deliverer_id 用于把登录账号关联到对应业务身份，均为逻辑引用，不建物理外键。
--   4. 测试账号密码统一为 123456，密码以 PBKDF2WithHmacSHA256 哈希保存。
-- ============================================================

USE silver_community;

CREATE TABLE IF NOT EXISTS sys_user (
  user_id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID（主键，自增）',
  username         VARCHAR(30)  NOT NULL COMMENT '登录用户名（唯一）',
  password_hash    VARCHAR(255) NOT NULL COMMENT '密码哈希：pbkdf2$迭代次数$salt$hash',
  real_name        VARCHAR(20)  NOT NULL COMMENT '真实姓名',
  phone            CHAR(11)     NULL COMMENT '手机号（11位）',
  role             VARCHAR(20)  NOT NULL COMMENT '角色：居民/社区工作人员/社区管理员/卫生服务站/食堂运营人员/配送员',
  archive_id       CHAR(15)     NULL COMMENT '居民档案编号（居民账号关联 resident_info.archive_id，如 ELD-2026-00128）',
  doctor_id        CHAR(6)      NULL COMMENT '医生工号（卫生服务站账号关联 doctor_info.doctor_id，如 010001）',
  deliverer_id     VARCHAR(8)   NULL COMMENT '配送员工号（配送员账号关联订单 deliverer_id，如 D001）',
  status           VARCHAR(4)   NOT NULL DEFAULT '启用' COMMENT '账号状态：启用/禁用',
  last_login_time  DATETIME     NULL COMMENT '最后登录时间',
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_auth_username (username),
  KEY idx_auth_role (role),
  KEY idx_auth_archive (archive_id),
  KEY idx_auth_doctor (doctor_id),
  CONSTRAINT chk_auth_role CHECK (role IN ('居民','社区工作人员','社区管理员','卫生服务站','食堂运营人员','配送员')),
  CONSTRAINT chk_auth_status CHECK (status IN ('启用','禁用')),
  CONSTRAINT chk_auth_phone CHECK (phone IS NULL OR CHAR_LENGTH(phone) = 11)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表（公共基础服务：统一登录账号与角色）';

CREATE TABLE IF NOT EXISTS sys_user_token (
  token        CHAR(32)  NOT NULL COMMENT '登录令牌（UUID 去掉横线，32位）',
  user_id      BIGINT    NOT NULL COMMENT '用户ID（外键，引用 sys_user.user_id）',
  expire_time  DATETIME  NOT NULL COMMENT '过期时间（登录后 24 小时）',
  create_time  DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登录时间',
  PRIMARY KEY (token),
  KEY idx_auth_token_user (user_id),
  KEY idx_auth_token_expire (expire_time),
  CONSTRAINT fk_auth_token_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id)
    ON UPDATE CASCADE ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='登录令牌表（公共基础服务：登录会话）';

-- ------------------------------------------------------------
-- 测试账号（密码统一 123456）
-- ------------------------------------------------------------
INSERT IGNORE INTO sys_user
  (username, password_hash, real_name, phone, role, archive_id, doctor_id, deliverer_id, status)
VALUES
  ('resident01', 'pbkdf2$120000$VqNthQhOnmeBB7tohrZ9Dg$xiMGx2WG/cSHZY+OitK/Q1dZVtUucR252B7eftYAOKA',
   '张大爷', '13800000001', '居民', 'ELD-2026-00128', NULL, NULL, '启用'),
  ('staff01', 'pbkdf2$120000$ngC0I2TMfRx3jBqFjGGxNQ$GV7LN0SrOj5dQKOsWt9kBay4qGMJd8T2O71OdfhSB4g',
   '李社工', '13800000002', '社区工作人员', NULL, NULL, NULL, '启用'),
  ('admin01', 'pbkdf2$120000$EeYhPnrZ7AjL956NHFOduA$q50WMqPQOQ40ce59zp4inlCS0MULlls1PenHKl2+UAg',
   '王管理员', '13800000003', '社区管理员', NULL, NULL, NULL, '启用'),
  ('doctor01', 'pbkdf2$120000$K6HGHxW+kXoFE0dXq4ZrBQ$dhsVI9JIOUq2hCdgYCgyH/yO0D4XRWdSFV5y06tES7M',
   '赵医生', '13800000004', '卫生服务站', NULL, '010001', NULL, '启用'),
  ('canteen01', 'pbkdf2$120000$f8vHwTRhNvbKDdhKOdQAqw$voaWenzyfciMjxXz3X8z5KhjHOXsk60HIceUOyG7GJE',
   '陈食堂', '13800000005', '食堂运营人员', NULL, NULL, NULL, '启用'),
  ('deliverer01', 'pbkdf2$120000$UGpmAAMnIF/GFpLdAfK0MQ$qNS29qM1bNPCgDjcTXvcowLhHXvm7q+Gpyjw5SzLK8g',
   '刘配送', '13800000006', '配送员', NULL, NULL, 'D001', '启用');
