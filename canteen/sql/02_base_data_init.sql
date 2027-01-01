-- ============================================================
-- 智慧社区 · 基础数据维护子系统  建表脚本（3 张档案表 + 1 张待审核表，按社区食堂主口径对齐）
-- 对应数据字典 DD v1.1 与新版分层 DFD：
--   D6 住宅信息（F2）  -> house_info.address_id   VARCHAR(16)  对应 order_info.address_id
--   D5 居民信息（F1）  -> resident_info.archive_id CHAR(15)   对应 order_info.archive_id / health_mock.archive_id
--   D8 医生档案（F3）  -> doctor_info.doctor_id   CHAR(6)    不变
--   F0 待审核信息表     -> pending_info.pending_id CHAR(12)   承接 1.4.1→1.4.2→社区管理员 的待审核队列
-- 说明：
--   1. 以社区食堂现有表结构为主：archive_id 用 CHAR(15)，address_id 用 VARCHAR(16)，
--      这样社区食堂的 order_info.archive_id / address_id 可以直接按编号关联基础数据维护表。
--   2. 兼容 canteen 样例：archive_id 可存 ELD-2026-00128（14 位），address_id 可存 ROOM-101（8 位），
--      也兼容原 DD 里的 10 位数字编号。
--   3. 按新版 DFD 建 3 张档案表；另外按 DD 的 F0 建 1 张 pending_info 待审核信息表，
--      用于存 1.4.1 查重后、1.4.2 审核中的三类待审核信息。
-- ============================================================

USE silver_community;

-- 1. 住宅信息表（D6 / F2）：被居民表引用，先建
CREATE TABLE IF NOT EXISTS house_info (
  address_id      VARCHAR(16)  NOT NULL COMMENT '住宅编号/地址编号（主键）：与社区食堂 order_info.address_id 对齐，可存 ROOM-101 或 10 位住宅编号',
  community_name  VARCHAR(20)  NOT NULL COMMENT '小区名称（2～20 个汉字）',
  building_no     CHAR(2)      NOT NULL COMMENT '楼栋号：01～99',
  unit_no         CHAR(1)      NOT NULL COMMENT '单元号：1～9',
  floor_no        CHAR(2)      NOT NULL COMMENT '楼层：01～99',
  room_no         CHAR(3)      NOT NULL COMMENT '房号：001～999',
  area            DECIMAL(5,1) NOT NULL COMMENT '建筑面积（平方米，10～1000，保留 1 位小数）',
  house_type      VARCHAR(4)   NOT NULL COMMENT '房屋类型：住宅/商铺/车库/其他',
  owner_name      VARCHAR(4)   NULL COMMENT '产权人（选填，2～4 个汉字）',
  PRIMARY KEY (address_id),
  UNIQUE KEY uk_house_address (community_name, building_no, unit_no, room_no),
  CONSTRAINT chk_house_id_len     CHECK (CHAR_LENGTH(address_id) BETWEEN 1 AND 16),
  CONSTRAINT chk_house_name_len   CHECK (CHAR_LENGTH(community_name) BETWEEN 2 AND 20),
  CONSTRAINT chk_house_building   CHECK (CHAR_LENGTH(building_no) = 2 AND building_no BETWEEN '01' AND '99'),
  CONSTRAINT chk_house_unit       CHECK (CHAR_LENGTH(unit_no) = 1 AND unit_no BETWEEN '1' AND '9'),
  CONSTRAINT chk_house_floor      CHECK (CHAR_LENGTH(floor_no) = 2 AND floor_no BETWEEN '01' AND '99'),
  CONSTRAINT chk_house_room       CHECK (CHAR_LENGTH(room_no) = 3 AND room_no BETWEEN '001' AND '999'),
  CONSTRAINT chk_house_area       CHECK (area BETWEEN 10 AND 1000),
  CONSTRAINT chk_house_type       CHECK (house_type IN ('住宅','商铺','车库','其他')),
  CONSTRAINT chk_house_owner      CHECK (owner_name IS NULL OR CHAR_LENGTH(owner_name) BETWEEN 2 AND 4)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='住宅信息表（D6 / DD：F2 住宅信息表，address_id 对齐食堂 order_info.address_id）';

-- 2. 居民信息表（D5 / F1）：archive_id 对齐社区食堂的居民档案编号
CREATE TABLE IF NOT EXISTS resident_info (
  archive_id        CHAR(15)     NOT NULL COMMENT '居民档案编号（主键）：对齐社区食堂 order_info.archive_id / health_mock.archive_id，如 ELD-2026-00128',
  name              VARCHAR(4)   NOT NULL COMMENT '姓名（2～4 个汉字）',
  gender            CHAR(1)      NOT NULL COMMENT '性别：男/女',
  id_card           CHAR(18)     NOT NULL COMMENT '身份证号（18 位，全表唯一）',
  phone             CHAR(11)     NOT NULL COMMENT '联系电话（11 位手机号）',
  address_id        VARCHAR(16)  NOT NULL COMMENT '住宅编号/地址编号（外键，引用 house_info.address_id，对齐食堂 order_info.address_id）',
  relation_to_head  VARCHAR(4)   NOT NULL COMMENT '与户主关系：户主/配偶/子女/父母/其他',
  birth_date        DATE         NOT NULL COMMENT '出生日期',
  id_face_info      VARCHAR(500) NULL COMMENT '证件或人脸信息（选填：证件照或人脸特征值）',
  PRIMARY KEY (archive_id),
  UNIQUE KEY uk_resident_idcard (id_card),
  KEY idx_resident_address (address_id),
  CONSTRAINT fk_resident_house FOREIGN KEY (address_id) REFERENCES house_info (address_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_resident_id_len    CHECK (CHAR_LENGTH(archive_id) BETWEEN 1 AND 15),
  CONSTRAINT chk_resident_name_len  CHECK (CHAR_LENGTH(name) BETWEEN 2 AND 4),
  CONSTRAINT chk_resident_gender    CHECK (gender IN ('男','女')),
  CONSTRAINT chk_resident_idcard    CHECK (CHAR_LENGTH(id_card) = 18),
  CONSTRAINT chk_resident_phone     CHECK (CHAR_LENGTH(phone) = 11),
  CONSTRAINT chk_resident_relation  CHECK (relation_to_head IN ('户主','配偶','子女','父母','其他'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='居民信息表（D5 / DD：F1 居民基础信息表，archive_id 对齐食堂 order_info.archive_id）';

-- 3. 医生档案表（D8 / F3）：社区食堂未引用，保持原结构
CREATE TABLE IF NOT EXISTS doctor_info (
  doctor_id        CHAR(6)      NOT NULL COMMENT '医生工号（主键）：2 位卫生服务站代码+4 位顺序号，如 010001',
  name             VARCHAR(4)   NOT NULL COMMENT '姓名（2～4 个汉字）',
  gender           CHAR(1)      NOT NULL COMMENT '性别：男/女',
  birth_date       DATE         NOT NULL COMMENT '出生日期',
  title            VARCHAR(6)   NOT NULL COMMENT '职称：主任医师/副主任医师/主治医师/医师',
  department       VARCHAR(4)   NOT NULL COMMENT '科室：全科/内科/儿科/中医科/其他',
  phone            CHAR(11)     NOT NULL COMMENT '联系电话（11 位手机号）',
  service_station  VARCHAR(20)  NOT NULL COMMENT '所属卫生服务站（2～20 个汉字）',
  license_no       CHAR(15)     NOT NULL COMMENT '执业证书编号（15 位数字或字母，全表唯一）',
  PRIMARY KEY (doctor_id),
  UNIQUE KEY uk_doctor_license (license_no),
  CONSTRAINT chk_doctor_id_len      CHECK (CHAR_LENGTH(doctor_id) = 6),
  CONSTRAINT chk_doctor_name_len    CHECK (CHAR_LENGTH(name) BETWEEN 2 AND 4),
  CONSTRAINT chk_doctor_gender      CHECK (gender IN ('男','女')),
  CONSTRAINT chk_doctor_title       CHECK (title IN ('主任医师','副主任医师','主治医师','医师')),
  CONSTRAINT chk_doctor_department  CHECK (department IN ('全科','内科','儿科','中医科','其他')),
  CONSTRAINT chk_doctor_phone       CHECK (CHAR_LENGTH(phone) = 11),
  CONSTRAINT chk_doctor_station_len CHECK (CHAR_LENGTH(service_station) BETWEEN 2 AND 20),
  CONSTRAINT chk_doctor_license_len CHECK (CHAR_LENGTH(license_no) = 15)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='医生档案表（D8 / DD：F3 医生信息表）';

-- 4. 待审核信息表（F0）：三类待审核信息的混合队列，对应 DFD 中的“待审核信息”数据流
CREATE TABLE IF NOT EXISTS pending_info (
  pending_id     CHAR(12)     NOT NULL COMMENT '待审核编号（主键）：4 位年份+2 位月份+2 位日期+4 位流水号，如 202612300001',
  info_type      TINYINT      NOT NULL COMMENT '信息类型：1 居民信息 / 2 住宅信息 / 3 医生信息',
  submitter      VARCHAR(20)  NOT NULL COMMENT '提交人（2～20 个字符）：居民姓名、社区工作人员姓名或卫生服务站名称',
  submit_time    DATE         NOT NULL COMMENT '提交时间（YYYY-MM-DD）',
  info_content   JSON         NOT NULL COMMENT '信息内容（JSON）：按 info_type 存居民/住宅/医生信息字段',
  audit_status   VARCHAR(4)   NOT NULL DEFAULT '待审核' COMMENT '审核状态：待审核/已通过/已退回',
  auditor        VARCHAR(8)   NULL COMMENT '审核人（社区管理员姓名，2～8 个字符）',
  audit_time     DATE         NULL COMMENT '审核时间（YYYY-MM-DD）',
  audit_opinion  VARCHAR(100) NULL COMMENT '审核意见（0～100 个汉字；审核状态为已退回时必填）',
  PRIMARY KEY (pending_id),
  KEY idx_pending_status_time (audit_status, submit_time),
  KEY idx_pending_type (info_type),
  CONSTRAINT chk_pending_id_len     CHECK (CHAR_LENGTH(pending_id) = 12),
  CONSTRAINT chk_pending_type       CHECK (info_type IN (1, 2, 3)),
  CONSTRAINT chk_pending_submitter  CHECK (CHAR_LENGTH(submitter) BETWEEN 2 AND 20),
  CONSTRAINT chk_pending_status     CHECK (audit_status IN ('待审核','已通过','已退回')),
  CONSTRAINT chk_pending_auditor    CHECK (auditor IS NULL OR CHAR_LENGTH(auditor) BETWEEN 2 AND 8),
  CONSTRAINT chk_pending_opinion    CHECK (audit_status <> '已退回' OR (audit_opinion IS NOT NULL AND CHAR_LENGTH(audit_opinion) >= 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='待审核信息表（F0，待审核信息数据流暂存）';
