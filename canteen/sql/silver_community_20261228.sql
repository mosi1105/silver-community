-- MySQL dump 10.13  Distrib 26.10.0, for Win64 (x86_64)
--
-- Host: 127.0.0.1    Database: silver_community
-- ------------------------------------------------------
-- Server version	26.10.0

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Current Database: `silver_community`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `silver_community` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `silver_community`;

--
-- Table structure for table `evaluation`
--

DROP TABLE IF EXISTS `evaluation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `evaluation` (
  `eval_id` int NOT NULL AUTO_INCREMENT COMMENT '评价编号（主键，自增）',
  `order_id` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '订单编号（外键，唯一：一单一评）',
  `score` tinyint NOT NULL COMMENT '满意度评分 1~5 的整数',
  `content` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '评价内容（文字）',
  `eval_time` datetime NOT NULL COMMENT '评价时间',
  `reply` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '运营方回复（可选）',
  PRIMARY KEY (`eval_id`),
  UNIQUE KEY `uk_eval_order` (`order_id`),
  KEY `idx_eval_time` (`eval_time`),
  CONSTRAINT `fk_eval_order` FOREIGN KEY (`order_id`) REFERENCES `order_info` (`order_id`),
  CONSTRAINT `chk_eval_score` CHECK ((`score` between 1 and 5))
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评价表（D4）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `evaluation`
--

LOCK TABLES `evaluation` WRITE;
/*!40000 ALTER TABLE `evaluation` DISABLE KEYS */;
INSERT INTO `evaluation` VALUES (1,'MEAL-20261228-0001',5,'低盐口味刚好，取餐也快。','2026-12-28 12:05:00','谢谢反馈，我们会继续把低盐餐做好。');
/*!40000 ALTER TABLE `evaluation` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `order_info`
--

DROP TABLE IF EXISTS `order_info`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_info` (
  `order_id` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '订单编号（主键），如 MEAL-20261124-0312',
  `archive_id` char(15) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '居民档案编号（逻辑外键，引用基础数据维护）',
  `meal_date` date NOT NULL COMMENT '订餐日期（用餐日期）',
  `meal_type` varchar(4) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '餐次：早餐/午餐/晚餐',
  `set_meal_id` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐编号（外键）',
  `dining_type` varchar(6) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '就餐方式：堂食/自取/配送上门',
  `diet_req` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '常规' COMMENT '下单时的膳食要求快照',
  `address_id` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '住宅编号（逻辑外键，仅配送上门必填）',
  `expect_time` datetime DEFAULT NULL COMMENT '期望送达或取餐时间',
  `order_status` varchar(6) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '待备餐' COMMENT '订单状态',
  `pickup_code` char(6) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '取餐码（堂食/自取生成，配送为空）',
  `deliverer_id` char(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '配送员编号（逻辑外键，堂食/自取为空）',
  `order_amount` decimal(8,2) NOT NULL COMMENT '订单金额（元）',
  `order_time` datetime NOT NULL COMMENT '下单时间',
  `check_time` datetime DEFAULT NULL COMMENT '核销时间',
  `check_photo` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '核销凭证：送达照片路径或编号',
  `cancel_reason` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '取消原因（已取消时必填）',
  PRIMARY KEY (`order_id`),
  KEY `idx_order_archive_date` (`archive_id`,`meal_date`),
  KEY `idx_order_status_time` (`order_status`,`expect_time`),
  KEY `idx_order_setmeal` (`set_meal_id`),
  CONSTRAINT `fk_order_setmeal` FOREIGN KEY (`set_meal_id`) REFERENCES `set_meal` (`set_meal_id`),
  CONSTRAINT `chk_order_amount` CHECK ((`order_amount` >= 0)),
  CONSTRAINT `chk_order_dietreq` CHECK ((`diet_req` in (_utf8mb4'常规',_utf8mb4'低盐',_utf8mb4'低糖',_utf8mb4'软食',_utf8mb4'流食'))),
  CONSTRAINT `chk_order_dining` CHECK ((`dining_type` in (_utf8mb4'堂食',_utf8mb4'自取',_utf8mb4'配送上门'))),
  CONSTRAINT `chk_order_mealtype` CHECK ((`meal_type` in (_utf8mb4'早餐',_utf8mb4'午餐',_utf8mb4'晚餐'))),
  CONSTRAINT `chk_order_status` CHECK ((`order_status` in (_utf8mb4'待备餐',_utf8mb4'备餐中',_utf8mb4'配送中',_utf8mb4'已取餐',_utf8mb4'已完成',_utf8mb4'已取消')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单表（D2）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `order_info`
--

LOCK TABLES `order_info` WRITE;
/*!40000 ALTER TABLE `order_info` DISABLE KEYS */;
INSERT INTO `order_info` VALUES ('MEAL-20261228-0001','ELD-2026-00128','2026-12-28','午餐','SET-L-012','堂食','低盐',NULL,'2026-12-28 12:00:00','已完成','A12B34',NULL,22.00,'2026-12-28 10:20:00',NULL,NULL,NULL);
/*!40000 ALTER TABLE `order_info` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `order_progress`
--

DROP TABLE IF EXISTS `order_progress`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_progress` (
  `progress_id` int NOT NULL AUTO_INCREMENT COMMENT '进度编号（主键，自增）',
  `order_id` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '订单编号（外键）',
  `node` varchar(6) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '进度节点：下单/备餐/装盒/配送中/送达核销',
  `node_time` datetime NOT NULL COMMENT '节点时间',
  `deliverer_id` char(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '配送员编号（配送中/送达核销时填写）',
  `operator` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '经办人（备餐人、配送员、签收人）',
  `remark` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
  PRIMARY KEY (`progress_id`),
  UNIQUE KEY `uk_progress_order_node` (`order_id`,`node`),
  KEY `idx_progress_order` (`order_id`,`node_time`),
  CONSTRAINT `fk_progress_order` FOREIGN KEY (`order_id`) REFERENCES `order_info` (`order_id`),
  CONSTRAINT `chk_progress_node` CHECK ((`node` in (_utf8mb4'下单',_utf8mb4'备餐',_utf8mb4'装盒',_utf8mb4'配送中',_utf8mb4'送达核销')))
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='订单进度表（D3）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `order_progress`
--

LOCK TABLES `order_progress` WRITE;
/*!40000 ALTER TABLE `order_progress` DISABLE KEYS */;
INSERT INTO `order_progress` VALUES (1,'MEAL-20261228-0001','下单','2026-12-28 10:20:00',NULL,'张子皓','居民提交订单，低盐要求已记录'),(2,'MEAL-20261228-0001','备餐','2026-12-28 10:35:00',NULL,'食堂王师傅','低盐单独标注'),(3,'MEAL-20261228-0001','装盒','2026-12-28 11:10:00',NULL,'食堂王师傅','贴取餐码 A12B34'),(4,'MEAL-20261228-0001','送达核销','2026-12-28 11:40:00',NULL,'张子皓','凭取餐码取餐（堂食）');
/*!40000 ALTER TABLE `order_progress` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `set_meal`
--

DROP TABLE IF EXISTS `set_meal`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `set_meal` (
  `set_meal_id` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐编号（主键），如 SET-L-012',
  `set_name` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐名称',
  `meal_type` varchar(4) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '适用餐次：早餐/午餐/晚餐',
  `content` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '套餐内容',
  `price` decimal(8,2) NOT NULL COMMENT '套餐价格（元）',
  `serving_time` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '供餐时段，如 11:00-12:30',
  `daily_limit` int DEFAULT NULL COMMENT '每日上限份数',
  `allergen` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '过敏原，如 花生、虾、牛奶',
  `diet_tag` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '膳食标签：低盐/低糖/软食/流食',
  `status` char(2) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '上架' COMMENT '状态：上架/下架（DD 原写 CHAR(1)，装不下两个汉字）',
  PRIMARY KEY (`set_meal_id`),
  KEY `idx_meal_status_type` (`status`,`meal_type`),
  CONSTRAINT `chk_setmeal_limit` CHECK (((`daily_limit` is null) or (`daily_limit` >= 0))),
  CONSTRAINT `chk_setmeal_mealtype` CHECK ((`meal_type` in (_utf8mb4'早餐',_utf8mb4'午餐',_utf8mb4'晚餐'))),
  CONSTRAINT `chk_setmeal_price` CHECK ((`price` >= 0)),
  CONSTRAINT `chk_setmeal_status` CHECK ((`status` in (_utf8mb4'上架',_utf8mb4'下架')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='套餐表（D1）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `set_meal`
--

LOCK TABLES `set_meal` WRITE;
/*!40000 ALTER TABLE `set_meal` DISABLE KEYS */;
INSERT INTO `set_meal` VALUES ('SET-B-001','小米粥鸡蛋早餐','早餐','小米粥、水煮蛋、馒头、凉拌小菜',8.00,'06:30-08:30',60,'鸡蛋、小麦','软食','上架'),('SET-B-002','手抓饼早餐','早餐','手抓饼、荷包蛋、生菜、火腿肠',8.00,'06:30-08:30',60,'鸡蛋、小麦','软食','上架'),('SET-D-001','南瓜粥配清蒸豆腐','晚餐','南瓜粥、清蒸豆腐、蒸红薯、时令青菜',12.00,'17:00-18:30',50,'大豆','低糖','上架'),('SET-D-002','番茄牛腩面','晚餐','番茄牛腩面、灼青菜',16.00,'17:00-18:30',40,'小麦',NULL,'下架'),('SET-L-012','清蒸鲈鱼低盐套餐','午餐','杂粮饭、清蒸鲈鱼、清炒时蔬、紫菜蛋花汤',22.00,'11:00-12:30',80,'鱼、海鲜','低盐','上架'),('SET-L-013','香菇鸡腿套餐','午餐','米饭、香菇鸡腿、清炒上海青、番茄蛋汤',18.00,'11:00-12:30',80,'鸡肉、鸡蛋',NULL,'上架');
/*!40000 ALTER TABLE `set_meal` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-12-28 21:59:21
