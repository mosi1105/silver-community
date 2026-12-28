-- ============================================================
-- 智慧社区 · 社区食堂子系统  建库建表脚本（对应 DD v1.1）
-- 用法：MySQL Workbench → File → Open SQL Script → 选本文件 → 点 ⚡ 执行
-- 注意：本脚本会 DROP 四张表再重建，只适合第一次练习/空库；
--       如果库里已经有你要保留的数据，先备份，不要直接重跑。
-- 与 DD 的唯一差异：set_meal.status 在 DD 里写成 CHAR(1)，
--       但它的取值是“上架 / 下架”两个汉字，CHAR(1) 装不下，这里用 CHAR(2)。
-- ============================================================

-- 1. 建库并切换
CREATE DATABASE IF NOT EXISTS silver_community
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE silver_community;

-- 2. 删除旧表（先删“子表”，再删“父表”，否则外键会拦）
DROP TABLE IF EXISTS evaluation;
DROP TABLE IF EXISTS order_progress;
DROP TABLE IF EXISTS order_info;
DROP TABLE IF EXISTS set_meal;

-- 3. 建表：先建被引用的父表 set_meal，再建订单表，最后建两张子表
CREATE TABLE set_meal (
  set_meal_id   VARCHAR(10)  NOT NULL COMMENT '套餐编号（主键），如 SET-L-012',
  set_name      VARCHAR(20)  NOT NULL COMMENT '套餐名称',
  meal_type     VARCHAR(4)   NOT NULL COMMENT '适用餐次：早餐/午餐/晚餐',
  content       VARCHAR(200) NOT NULL COMMENT '套餐内容',
  price         DECIMAL(8,2) NOT NULL COMMENT '套餐价格（元）',
  serving_time  VARCHAR(20)  NULL COMMENT '供餐时段，如 11:00-12:30',
  daily_limit   INT          NULL COMMENT '每日上限份数',
  allergen      VARCHAR(100) NULL COMMENT '过敏原，如 花生、虾、牛奶',
  diet_tag      VARCHAR(50)  NULL COMMENT '膳食标签：低盐/低糖/软食/流食',
  status        CHAR(2)      NOT NULL DEFAULT '上架' COMMENT '状态：上架/下架（DD 原写 CHAR(1)，长度不够）',
  PRIMARY KEY (set_meal_id),
  KEY idx_meal_status_type (status, meal_type),
  CONSTRAINT chk_setmeal_mealtype CHECK (meal_type IN ('早餐','午餐','晚餐')),
  CONSTRAINT chk_setmeal_status   CHECK (status IN ('上架','下架')),
  CONSTRAINT chk_setmeal_price    CHECK (price >= 0),
  CONSTRAINT chk_setmeal_limit    CHECK (daily_limit IS NULL OR daily_limit >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='套餐表（D1）';

CREATE TABLE order_info (
  order_id       VARCHAR(20)  NOT NULL COMMENT '订单编号（主键），如 MEAL-20261124-0312',
  archive_id     CHAR(15)     NOT NULL COMMENT '居民档案编号（逻辑外键，引用基础数据维护）',
  meal_date      DATE         NOT NULL COMMENT '订餐日期（用餐日期）',
  meal_type      VARCHAR(4)   NOT NULL COMMENT '餐次：早餐/午餐/晚餐',
  set_meal_id    VARCHAR(10)  NOT NULL COMMENT '套餐编号（外键）',
  dining_type    VARCHAR(6)   NOT NULL COMMENT '就餐方式：堂食/自取/配送上门',
  diet_req       VARCHAR(20)  NOT NULL DEFAULT '常规' COMMENT '下单时的膳食要求快照',
  address_id     VARCHAR(16)  NULL COMMENT '住宅编号（逻辑外键，仅配送上门必填）',
  expect_time    DATETIME     NULL COMMENT '期望送达或取餐时间',
  order_status   VARCHAR(6)   NOT NULL DEFAULT '待备餐' COMMENT '订单状态',
  pickup_code    CHAR(6)      NULL COMMENT '取餐码（堂食/自取生成，配送为空）',
  deliverer_id   CHAR(8)      NULL COMMENT '配送员编号（逻辑外键，堂食/自取为空）',
  order_amount   DECIMAL(8,2) NOT NULL COMMENT '订单金额（元）',
  order_time     DATETIME     NOT NULL COMMENT '下单时间',
  check_time     DATETIME     NULL COMMENT '核销时间',
  check_photo    VARCHAR(200) NULL COMMENT '核销凭证：送达照片路径或编号',
  cancel_reason  VARCHAR(100) NULL COMMENT '取消原因（已取消时必填）',
  PRIMARY KEY (order_id),
  KEY idx_order_archive_date (archive_id, meal_date),
  KEY idx_order_status_time (order_status, expect_time),
  KEY idx_order_setmeal (set_meal_id),
  CONSTRAINT fk_order_setmeal FOREIGN KEY (set_meal_id) REFERENCES set_meal (set_meal_id),
  CONSTRAINT chk_order_mealtype  CHECK (meal_type IN ('早餐','午餐','晚餐')),
  CONSTRAINT chk_order_dining    CHECK (dining_type IN ('堂食','自取','配送上门')),
  CONSTRAINT chk_order_dietreq   CHECK (diet_req IN ('常规','低盐','低糖','软食','流食')),
  CONSTRAINT chk_order_status    CHECK (order_status IN ('待备餐','备餐中','配送中','已取餐','已完成','已取消')),
  CONSTRAINT chk_order_amount    CHECK (order_amount >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单表（D2）';

CREATE TABLE order_progress (
  progress_id   INT          NOT NULL AUTO_INCREMENT COMMENT '进度编号（主键，自增）',
  order_id      VARCHAR(20)  NOT NULL COMMENT '订单编号（外键）',
  node          VARCHAR(6)   NOT NULL COMMENT '进度节点：下单/备餐/装盒/配送中/送达核销',
  node_time     DATETIME     NOT NULL COMMENT '节点时间',
  deliverer_id  CHAR(8)      NULL COMMENT '配送员编号（配送中/送达核销时填写）',
  operator      VARCHAR(20)  NULL COMMENT '经办人（备餐人、配送员、签收人）',
  remark        VARCHAR(100) NULL COMMENT '备注',
  PRIMARY KEY (progress_id),
  UNIQUE KEY uk_progress_order_node (order_id, node),
  KEY idx_progress_order (order_id, node_time),
  CONSTRAINT fk_progress_order FOREIGN KEY (order_id) REFERENCES order_info (order_id),
  CONSTRAINT chk_progress_node CHECK (node IN ('下单','备餐','装盒','配送中','送达核销'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单进度表（D3）';

CREATE TABLE evaluation (
  eval_id    INT          NOT NULL AUTO_INCREMENT COMMENT '评价编号（主键，自增）',
  order_id   VARCHAR(20)  NOT NULL COMMENT '订单编号（外键，唯一：一单一评）',
  score      TINYINT      NOT NULL COMMENT '满意度评分 1~5 的整数',
  content    VARCHAR(200) NULL COMMENT '评价内容（文字）',
  eval_time  DATETIME     NOT NULL COMMENT '评价时间',
  reply      VARCHAR(200) NULL COMMENT '运营方回复（可选）',
  PRIMARY KEY (eval_id),
  UNIQUE KEY uk_eval_order (order_id),
  KEY idx_eval_time (eval_time),
  CONSTRAINT fk_eval_order FOREIGN KEY (order_id) REFERENCES order_info (order_id),
  CONSTRAINT chk_eval_score CHECK (score BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评价表（D4）';

-- 4. 先放几条套餐数据（下一步“看套餐 / 选套餐”要有东西可看）
INSERT INTO set_meal
  (set_meal_id, set_name, meal_type, content, price, serving_time, daily_limit, allergen, diet_tag, status)
VALUES
  ('SET-B-001', '小米粥鸡蛋早餐', '早餐', '小米粥、水煮蛋、馒头、凉拌小菜', 8.00, '06:30-08:30', 60, '鸡蛋、小麦', '软食', '上架'),
  ('SET-L-012', '清蒸鲈鱼低盐套餐', '午餐', '杂粮饭、清蒸鲈鱼、清炒时蔬、紫菜蛋花汤', 22.00, '11:00-12:30', 80, '鱼、海鲜', '低盐', '上架'),
  ('SET-L-013', '香菇鸡腿套餐', '午餐', '米饭、香菇鸡腿、清炒上海青、番茄蛋汤', 18.00, '11:00-12:30', 80, '鸡肉、鸡蛋', NULL, '上架'),
  ('SET-D-001', '南瓜粥配清蒸豆腐', '晚餐', '南瓜粥、清蒸豆腐、蒸红薯、时令青菜', 12.00, '17:00-18:30', 50, '大豆', '低糖', '上架'),
  ('SET-D-002', '番茄牛腩面', '晚餐', '番茄牛腩面、灼青菜', 16.00, '17:00-18:30', 40, '小麦', NULL, '下架');
