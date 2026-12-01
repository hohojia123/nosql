-- =====================================================================
-- 课程作业 2：编程访问 NoSQL 数据库（Redis）
-- 库名：`db-nosql`（带横线，必须加反引号）
-- 说明：本脚本由本人执行；项目里的应用只做查询/增删改业务数据，不自动建库建表。
-- =====================================================================

CREATE DATABASE IF NOT EXISTS `db-nosql`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;

USE `db-nosql`;

DROP TABLE IF EXISTS inventory;
DROP TABLE IF EXISTS product;
DROP TABLE IF EXISTS `user`;

-- ---------------------------------------------------------------------
-- 1. 用户表：登录场景使用；password 存 SHA-256 加盐结果，格式 salt$hash
-- ---------------------------------------------------------------------
CREATE TABLE `user` (
    user_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    phone      VARCHAR(20)  NOT NULL COMMENT '手机号',
    password   VARCHAR(128) NOT NULL COMMENT 'SHA-256 加盐密码，格式 salt$hash',
    nickname   VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    status     TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1正常 0禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_user_phone (phone)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- ---------------------------------------------------------------------
-- 2. 商品表
-- ---------------------------------------------------------------------
CREATE TABLE product (
    product_id   BIGINT        NOT NULL AUTO_INCREMENT COMMENT '商品ID',
    product_name VARCHAR(100)  NOT NULL COMMENT '商品名称',
    price        DECIMAL(10,2) NOT NULL COMMENT '价格',
    status       TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1上架 0下架',
    created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (product_id),
    KEY idx_product_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品表';

-- ---------------------------------------------------------------------
-- 3. 库存表：与 product 1-1，DELETE 级联；CHECK 保证库存不为负
-- ---------------------------------------------------------------------
CREATE TABLE inventory (
    product_id BIGINT NOT NULL COMMENT '商品ID',
    stock_qty  INT    NOT NULL DEFAULT 0 COMMENT '库存数量',
    PRIMARY KEY (product_id),
    CONSTRAINT fk_inventory_product
        FOREIGN KEY (product_id) REFERENCES product (product_id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_inventory_stock_qty CHECK (stock_qty >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存表';

-- ---------------------------------------------------------------------
-- 种子数据
-- 演示账号：13800000000 / 123456
-- password = salt$SHA-256(salt + 明文)，salt 固定便于复现
-- ---------------------------------------------------------------------
INSERT INTO `user` (user_id, phone, password, nickname, status)
VALUES (1, '13800000000',
        '0123456789abcdef$bd40fff07c089100cc7e65ee68a59d4529f993c03eb964ddb0c5763b1b88cc78',
        '演示用户', 1);

INSERT INTO product (product_id, product_name, price, status)
VALUES (1001, '机械键盘', 299.00, 1),
       (1002, '无线鼠标', 89.90, 1),
       (1003, '27寸显示器', 1299.00, 1);

INSERT INTO inventory (product_id, stock_qty)
VALUES (1001, 100),
       (1002, 100),
       (1003, 50);

-- 秒杀演示前可把 1001 库存重置为 100：
-- UPDATE inventory SET stock_qty = 100 WHERE product_id = 1001;
