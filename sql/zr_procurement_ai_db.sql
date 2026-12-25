-- ============================================================
-- 采购商品数据智能分析与异常跟进平台
-- 数据库: zr_procurement_ai_db (新建，使用前确认不存在)
-- MySQL 8.0 / utf8mb4
-- 执行: mysql -uroot -proot < sql/zr_procurement_ai_db.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS `zr_procurement_ai_db`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
USE `zr_procurement_ai_db`;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS `nl_query_log`;
DROP TABLE IF EXISTS `anomaly_status_log`;
DROP TABLE IF EXISTS `anomaly_record`;
DROP TABLE IF EXISTS `product_op_log`;
DROP TABLE IF EXISTS `product`;
DROP TABLE IF EXISTS `import_batch`;
DROP TABLE IF EXISTS `schema_meta`;
DROP TABLE IF EXISTS `sys_user`;
SET FOREIGN_KEY_CHECKS = 1;

-- 只读账号：供 AI 问数模块专用，从数据库权限层兜底「AI 不执行写操作」
CREATE USER IF NOT EXISTS 'zr_readonly'@'%' IDENTIFIED BY 'zr_readonly';
GRANT SELECT ON `zr_procurement_ai_db`.* TO 'zr_readonly'@'%';
FLUSH PRIVILEGES;

-- 1. 系统用户
CREATE TABLE `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL COMMENT '用户名',
  `password_hash` VARCHAR(128) NOT NULL COMMENT 'BCrypt 密码',
  `display_name` VARCHAR(64) COMMENT '显示名',
  `role` VARCHAR(32) NOT NULL DEFAULT 'ADMIN' COMMENT 'ADMIN/ANALYST/HANDLER',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户';

-- 2. 导入批次
CREATE TABLE `import_batch` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `batch_no` VARCHAR(64) NOT NULL COMMENT '批次号',
  `file_name` VARCHAR(255) COMMENT '文件名',
  `total_rows` INT DEFAULT 0,
  `success_rows` INT DEFAULT 0,
  `fail_rows` INT DEFAULT 0,
  `skip_rows` INT DEFAULT 0,
  `status` VARCHAR(16) DEFAULT 'DONE',
  `operator` VARCHAR(64),
  `error_file` VARCHAR(255),
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_batch_no` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='导入批次';

-- 3. 商品主表
CREATE TABLE `product` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `sku_code` VARCHAR(64) NOT NULL COMMENT '商品编码(SKU)',
  `name` VARCHAR(128) NOT NULL COMMENT '商品名称',
  `category` VARCHAR(64) NOT NULL COMMENT '分类',
  `brand` VARCHAR(64) COMMENT '品牌',
  `spec` VARCHAR(64) COMMENT '规格',
  `unit` VARCHAR(16) COMMENT '单位',
  `purchase_price` DECIMAL(12,2) COMMENT '采购价',
  `sale_price` DECIMAL(12,2) COMMENT '销售价',
  `stock` INT DEFAULT 0 COMMENT '库存',
  `status` TINYINT DEFAULT 1 COMMENT '1启用 0停用',
  `batch_no` VARCHAR(64) COMMENT '来源批次',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sku` (`sku_code`),
  KEY `idx_category` (`category`),
  KEY `idx_batch` (`batch_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品主表';

-- 4. 商品操作流水（异常数据来源）
CREATE TABLE `product_op_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `serial_no` VARCHAR(64) COMMENT '操作流水号',
  `sku_code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128),
  `category` VARCHAR(64),
  `op_type` VARCHAR(16) NOT NULL COMMENT 'CREATE/UPDATE/DELETE',
  `op_result` VARCHAR(16) NOT NULL COMMENT 'SUCCESS/FAILED',
  `fail_reason` VARCHAR(256) COMMENT '失败原因',
  `operator` VARCHAR(64),
  `op_time` DATETIME,
  `batch_no` VARCHAR(64),
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_sku` (`sku_code`),
  KEY `idx_result` (`op_result`),
  KEY `idx_optime` (`op_time`),
  KEY `idx_serial` (`serial_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品操作流水';

-- 5. 异常台账
CREATE TABLE `anomaly_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `anomaly_no` VARCHAR(64) NOT NULL COMMENT '异常编号',
  `op_log_id` BIGINT COMMENT '关联流水ID',
  `sku_code` VARCHAR(64),
  `name` VARCHAR(128),
  `category` VARCHAR(64),
  `anomaly_type` VARCHAR(24) NOT NULL COMMENT 'CREATE_FAILED/UPDATE_FAILED/DELETE_FAILED',
  `severity` VARCHAR(8) NOT NULL COMMENT 'HIGH/MEDIUM/LOW',
  `status` VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PROCESSING/RESOLVED/IGNORED',
  `fail_reason` VARCHAR(256),
  `handler` VARCHAR(64),
  `handle_note` TEXT,
  `handle_time` DATETIME,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `version` INT DEFAULT 0 COMMENT '乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_anomaly_no` (`anomaly_no`),
  KEY `idx_type_status` (`anomaly_type`, `status`),
  KEY `idx_createtime` (`create_time`),
  KEY `idx_sku` (`sku_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异常台账';

-- 6. 异常流转日志
CREATE TABLE `anomaly_status_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `anomaly_id` BIGINT NOT NULL,
  `anomaly_no` VARCHAR(64),
  `from_status` VARCHAR(16),
  `to_status` VARCHAR(16),
  `operator` VARCHAR(64),
  `note` TEXT,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_anomaly` (`anomaly_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异常流转日志';

-- 7. 自然语言查询记录
CREATE TABLE `nl_query_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `question` TEXT,
  `generated_sql` TEXT,
  `chart_type` VARCHAR(16),
  `risk_level` VARCHAR(16),
  `confirmed` TINYINT DEFAULT 0,
  `blocked` TINYINT DEFAULT 0,
  `block_reason` VARCHAR(256),
  `result_rows` INT DEFAULT 0,
  `cost_ms` INT DEFAULT 0,
  `user_id` BIGINT,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_createtime` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='自然语言查询记录';

-- 8. 表结构元数据（供 AI 注入 Prompt）
CREATE TABLE `schema_meta` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `table_name` VARCHAR(64) NOT NULL,
  `column_name` VARCHAR(64) NOT NULL,
  `data_type` VARCHAR(32),
  `comment` VARCHAR(128),
  `enum_values` VARCHAR(256),
  `sample_value` VARCHAR(128),
  `queryable` TINYINT DEFAULT 1 COMMENT '是否允许 AI 查询',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_table_col` (`table_name`, `column_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='表结构元数据';

-- ============================================================
-- 初始化元数据（AI Text-to-SQL 的知识来源）
-- ============================================================
INSERT INTO `schema_meta` (`table_name`,`column_name`,`data_type`,`comment`,`enum_values`,`sample_value`) VALUES
('product','sku_code','VARCHAR','商品编码SKU',NULL,'SKU-FD-0001'),
('product','name','VARCHAR','商品名称',NULL,'伊利纯牛奶250ml'),
('product','category','VARCHAR','商品分类','食品饮料/日用百货/办公用品/数码家电/服饰鞋帽','食品饮料'),
('product','brand','VARCHAR','品牌',NULL,'伊利'),
('product','spec','VARCHAR','规格',NULL,'250ml*12'),
('product','unit','VARCHAR','单位',NULL,'箱'),
('product','purchase_price','DECIMAL','采购价(元)',NULL,'45.00'),
('product','sale_price','DECIMAL','销售价(元)',NULL,'59.90'),
('product','stock','INT','库存数量',NULL,'120'),
('product','status','TINYINT','状态','1启用/0停用','1'),
('product','create_time','DATETIME','创建时间',NULL,'2026-12-01 10:00:00'),
('product_op_log','serial_no','VARCHAR','操作流水号',NULL,'OP-00001'),
('product_op_log','sku_code','VARCHAR','商品编码SKU',NULL,'SKU-FD-0001'),
('product_op_log','name','VARCHAR','商品名称',NULL,'伊利纯牛奶250ml'),
('product_op_log','category','VARCHAR','商品分类','食品饮料/日用百货/办公用品/数码家电/服饰鞋帽','食品饮料'),
('product_op_log','op_type','VARCHAR','操作类型','CREATE新增/UPDATE修改/DELETE删除','CREATE'),
('product_op_log','op_result','VARCHAR','操作结果','SUCCESS成功/FAILED失败','FAILED'),
('product_op_log','fail_reason','VARCHAR','失败原因','编码已存在/库存不足/权限不足/字段格式错误/分类不存在/并发冲突/数据被引用无法删除','编码已存在'),
('product_op_log','operator','VARCHAR','操作人',NULL,'操作员'),
('product_op_log','op_time','DATETIME','操作时间',NULL,'2026-12-20 14:30:00'),
('product_op_log','batch_no','VARCHAR','导入批次号',NULL,'BATCH-20261220-001'),
('anomaly_record','anomaly_no','VARCHAR','异常编号',NULL,'ANOM-00001'),
('anomaly_record','sku_code','VARCHAR','商品编码SKU',NULL,'SKU-FD-0001'),
('anomaly_record','name','VARCHAR','商品名称',NULL,'伊利纯牛奶250ml'),
('anomaly_record','category','VARCHAR','商品分类','食品饮料/日用百货/办公用品/数码家电/服饰鞋帽','食品饮料'),
('anomaly_record','anomaly_type','VARCHAR','异常类型','CREATE_FAILED新增失败/UPDATE_FAILED修改失败/DELETE_FAILED删除失败','CREATE_FAILED'),
('anomaly_record','severity','VARCHAR','异常等级','HIGH高/MEDIUM中/LOW低','HIGH'),
('anomaly_record','status','VARCHAR','处理状态','PENDING待处理/PROCESSING处理中/RESOLVED已解决/IGNORED已忽略','PENDING'),
('anomaly_record','fail_reason','VARCHAR','失败原因','编码已存在/库存不足/权限不足/字段格式错误/分类不存在/并发冲突/数据被引用无法删除','权限不足'),
('anomaly_record','handler','VARCHAR','处理人',NULL,'操作员'),
('anomaly_record','create_time','DATETIME','异常产生时间',NULL,'2026-12-20 14:30:00');

-- ============================================================
-- 初始化业务数据（管理员账号由后端启动时按环境变量 ZR_ADMIN_USERNAME / ZR_ADMIN_PASSWORD 以 BCrypt 初始化）
-- ============================================================
INSERT INTO `import_batch` (`batch_no`,`file_name`,`total_rows`,`success_rows`,`fail_rows`,`status`,`operator`) VALUES
('BATCH-001','采购商品操作明细_12月第1批.xlsx',60,49,11,'DONE','操作员'),
('BATCH-002','采购商品操作明细_12月第2批.xlsx',40,32,8,'DONE','操作员');

-- 商品主数据（覆盖 5 大分类）
INSERT INTO `product` (`sku_code`,`name`,`category`,`brand`,`spec`,`unit`,`purchase_price`,`sale_price`,`stock`,`batch_no`) VALUES
('SKU-FD-0001','伊利纯牛奶','食品饮料','伊利','250ml*12','箱',45.00,59.90,120,'BATCH-001'),
('SKU-FD-0002','农夫山泉饮用水','食品饮料','农夫山泉','550ml*24','箱',28.00,38.00,300,'BATCH-001'),
('SKU-FD-0003','三只松鼠每日坚果','食品饮料','三只松鼠','750g','盒',68.00,89.90,85,'BATCH-001'),
('SKU-FD-0004','蒙牛酸奶','食品饮料','蒙牛','200g*12','箱',36.00,49.90,0,'BATCH-001'),
('SKU-FD-0005','可口可乐','食品饮料','可口可乐','330ml*24','箱',42.00,55.00,210,'BATCH-002'),
('SKU-RY-0001','维达抽纸','日用百货','维达','3层*150抽*24','箱',52.00,69.90,160,'BATCH-001'),
('SKU-RY-0002','蓝月亮洗衣液','日用百货','蓝月亮','3kg','瓶',39.00,52.90,95,'BATCH-001'),
('SKU-RY-0003','清风卷纸','日用百货','清风','4层*140g*10','提',32.00,44.90,140,'BATCH-001'),
('SKU-RY-0004','舒肤佳香皂','日用百货','舒肤佳','125g*4','组',22.00,31.90,0,'BATCH-002'),
('SKU-BG-0001','晨光中性笔','办公用品','晨光','0.5mm*12','盒',18.00,26.00,260,'BATCH-001'),
('SKU-BG-0002','得力A4复印纸','办公用品','得力','70g*500张','包',24.00,32.90,190,'BATCH-001'),
('SKU-BG-0003','齐心文件夹','办公用品','齐心','A4*10个','套',30.00,42.00,70,'BATCH-001'),
('SKU-BG-0004','双飞燕鼠标','办公用品','双飞燕','有线光电','个',35.00,49.00,0,'BATCH-002'),
('SKU-DG-0001','联想无线键鼠','数码家电','联想','KM480','套',89.00,129.00,55,'BATCH-001'),
('SKU-DG-0002','公牛插排','数码家电','公牛','6位*3米','个',45.00,62.00,110,'BATCH-001'),
('SKU-DG-0003','飞利浦台灯','数码家电','飞利浦','LED护眼','台',118.00,169.00,40,'BATCH-001'),
('SKU-DG-0004','罗技U盘','数码家电','罗技','32G','个',42.00,59.90,0,'BATCH-002'),
('SKU-FS-0001','海澜之家衬衫','服饰鞋帽','海澜之家','L码','件',98.00,159.00,65,'BATCH-001'),
('SKU-FS-0002','李宁运动鞋','服饰鞋帽','李宁','42码','双',210.00,329.00,34,'BATCH-001'),
('SKU-FS-0003','南极人保暖衣','服饰鞋帽','南极人','XL码','套',76.00,119.00,0,'BATCH-002');

-- 操作流水：成功记录 + 失败记录
INSERT INTO `product_op_log` (`serial_no`,`sku_code`,`name`,`category`,`op_type`,`op_result`,`fail_reason`,`operator`,`op_time`,`batch_no`) VALUES
('OP-00001','SKU-FD-0001','伊利纯牛奶','食品饮料','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 18 DAY,'BATCH-001'),
('OP-00002','SKU-FD-0002','农夫山泉饮用水','食品饮料','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 18 DAY,'BATCH-001'),
('OP-00003','SKU-FD-0003','三只松鼠每日坚果','食品饮料','UPDATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 17 DAY,'BATCH-001'),
('OP-00004','SKU-FD-0004','蒙牛酸奶','食品饮料','CREATE','FAILED','编码已存在','操作员',NOW() - INTERVAL 16 DAY,'BATCH-001'),
('OP-00005','SKU-FD-0004','蒙牛酸奶','食品饮料','UPDATE','FAILED','库存不足','操作员',NOW() - INTERVAL 15 DAY,'BATCH-001'),
('OP-00006','SKU-FD-0004','蒙牛酸奶','食品饮料','DELETE','FAILED','数据被引用无法删除','操作员',NOW() - INTERVAL 14 DAY,'BATCH-001'),
('OP-00007','SKU-FD-0005','可口可乐','食品饮料','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 13 DAY,'BATCH-002'),
('OP-00008','SKU-RY-0001','维达抽纸','日用百货','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 12 DAY,'BATCH-001'),
('OP-00009','SKU-RY-0002','蓝月亮洗衣液','日用百货','UPDATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 12 DAY,'BATCH-001'),
('OP-00010','SKU-RY-0004','舒肤佳香皂','日用百货','CREATE','FAILED','字段格式错误','操作员',NOW() - INTERVAL 11 DAY,'BATCH-002'),
('OP-00011','SKU-RY-0004','舒肤佳香皂','日用百货','UPDATE','FAILED','权限不足','操作员',NOW() - INTERVAL 10 DAY,'BATCH-002'),
('OP-00012','SKU-BG-0001','晨光中性笔','办公用品','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 9 DAY,'BATCH-001'),
('OP-00013','SKU-BG-0002','得力A4复印纸','办公用品','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 9 DAY,'BATCH-001'),
('OP-00014','SKU-BG-0003','齐心文件夹','办公用品','UPDATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 8 DAY,'BATCH-001'),
('OP-00015','SKU-BG-0004','双飞燕鼠标','办公用品','CREATE','FAILED','分类不存在','操作员',NOW() - INTERVAL 8 DAY,'BATCH-002'),
('OP-00016','SKU-BG-0004','双飞燕鼠标','办公用品','UPDATE','FAILED','并发冲突','操作员',NOW() - INTERVAL 7 DAY,'BATCH-002'),
('OP-00017','SKU-DG-0001','联想无线键鼠','数码家电','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 7 DAY,'BATCH-001'),
('OP-00018','SKU-DG-0002','公牛插排','数码家电','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 6 DAY,'BATCH-001'),
('OP-00019','SKU-DG-0003','飞利浦台灯','数码家电','UPDATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 6 DAY,'BATCH-001'),
('OP-00020','SKU-DG-0004','罗技U盘','数码家电','CREATE','FAILED','编码已存在','操作员',NOW() - INTERVAL 5 DAY,'BATCH-002'),
('OP-00021','SKU-DG-0004','罗技U盘','数码家电','DELETE','FAILED','权限不足','操作员',NOW() - INTERVAL 5 DAY,'BATCH-002'),
('OP-00022','SKU-FS-0001','海澜之家衬衫','服饰鞋帽','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 4 DAY,'BATCH-001'),
('OP-00023','SKU-FS-0002','李宁运动鞋','服饰鞋帽','CREATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 4 DAY,'BATCH-001'),
('OP-00024','SKU-FS-0003','南极人保暖衣','服饰鞋帽','CREATE','FAILED','库存不足','操作员',NOW() - INTERVAL 3 DAY,'BATCH-002'),
('OP-00025','SKU-FS-0003','南极人保暖衣','服饰鞋帽','UPDATE','FAILED','字段格式错误','操作员',NOW() - INTERVAL 2 DAY,'BATCH-002'),
('OP-00026','SKU-FD-0004','蒙牛酸奶','食品饮料','UPDATE','FAILED','库存不足','操作员',NOW() - INTERVAL 2 DAY,'BATCH-002'),
('OP-00027','SKU-RY-0004','舒肤佳香皂','日用百货','DELETE','FAILED','数据被引用无法删除','操作员',NOW() - INTERVAL 1 DAY,'BATCH-002'),
('OP-00028','SKU-BG-0004','双飞燕鼠标','办公用品','CREATE','FAILED','分类不存在','操作员',NOW() - INTERVAL 1 DAY,'BATCH-002'),
('OP-00029','SKU-FD-0001','伊利纯牛奶','食品饮料','UPDATE','SUCCESS',NULL,'操作员',NOW() - INTERVAL 1 DAY,'BATCH-002'),
('OP-00030','SKU-DG-0001','联想无线键鼠','数码家电','DELETE','FAILED','权限不足','操作员',NOW(),'BATCH-002');

-- 异常台账（对应上述 19 条 FAILED 流水）
INSERT INTO `anomaly_record` (`anomaly_no`,`sku_code`,`name`,`category`,`anomaly_type`,`severity`,`status`,`fail_reason`,`create_time`) VALUES
('ANOM-0001','SKU-FD-0004','蒙牛酸奶','食品饮料','CREATE_FAILED','HIGH','PENDING','编码已存在',NOW() - INTERVAL 16 DAY),
('ANOM-0002','SKU-FD-0004','蒙牛酸奶','食品饮料','UPDATE_FAILED','HIGH','PROCESSING','库存不足',NOW() - INTERVAL 15 DAY),
('ANOM-0003','SKU-FD-0004','蒙牛酸奶','食品饮料','DELETE_FAILED','HIGH','PENDING','数据被引用无法删除',NOW() - INTERVAL 14 DAY),
('ANOM-0004','SKU-RY-0004','舒肤佳香皂','日用百货','CREATE_FAILED','MEDIUM','PENDING','字段格式错误',NOW() - INTERVAL 11 DAY),
('ANOM-0005','SKU-RY-0004','舒肤佳香皂','日用百货','UPDATE_FAILED','HIGH','PROCESSING','权限不足',NOW() - INTERVAL 10 DAY),
('ANOM-0006','SKU-BG-0004','双飞燕鼠标','办公用品','CREATE_FAILED','HIGH','PENDING','分类不存在',NOW() - INTERVAL 8 DAY),
('ANOM-0007','SKU-BG-0004','双飞燕鼠标','办公用品','UPDATE_FAILED','MEDIUM','RESOLVED','并发冲突',NOW() - INTERVAL 7 DAY),
('ANOM-0008','SKU-DG-0004','罗技U盘','数码家电','CREATE_FAILED','HIGH','PENDING','编码已存在',NOW() - INTERVAL 5 DAY),
('ANOM-0009','SKU-DG-0004','罗技U盘','数码家电','DELETE_FAILED','HIGH','PENDING','权限不足',NOW() - INTERVAL 5 DAY),
('ANOM-0010','SKU-FS-0003','南极人保暖衣','服饰鞋帽','CREATE_FAILED','MEDIUM','PROCESSING','库存不足',NOW() - INTERVAL 3 DAY),
('ANOM-0011','SKU-FS-0003','南极人保暖衣','服饰鞋帽','UPDATE_FAILED','MEDIUM','PENDING','字段格式错误',NOW() - INTERVAL 2 DAY),
('ANOM-0012','SKU-FD-0004','蒙牛酸奶','食品饮料','UPDATE_FAILED','HIGH','PENDING','库存不足',NOW() - INTERVAL 2 DAY),
('ANOM-0013','SKU-RY-0004','舒肤佳香皂','日用百货','DELETE_FAILED','HIGH','IGNORED','数据被引用无法删除',NOW() - INTERVAL 1 DAY),
('ANOM-0014','SKU-BG-0004','双飞燕鼠标','办公用品','CREATE_FAILED','HIGH','PENDING','分类不存在',NOW() - INTERVAL 1 DAY),
('ANOM-0015','SKU-DG-0001','联想无线键鼠','数码家电','DELETE_FAILED','HIGH','PENDING','权限不足',NOW());

INSERT INTO `anomaly_status_log` (`anomaly_id`,`anomaly_no`,`from_status`,`to_status`,`operator`,`note`) VALUES
(2,'ANOM-0002',NULL,'PENDING','system','导入自动生成'),
(2,'ANOM-0002','PENDING','PROCESSING','操作员','已联系仓库核对库存'),
(7,'ANOM-0007',NULL,'PENDING','system','导入自动生成'),
(7,'ANOM-0007','PENDING','RESOLVED','操作员','重试后成功，已关闭');
