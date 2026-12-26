CREATE TABLE IF NOT EXISTS orders (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_no VARCHAR(32) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    channel VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    ordered_on DATE NOT NULL,

    sku VARCHAR(32) NOT NULL,
    product_name VARCHAR(80) NOT NULL,
    category VARCHAR(32) NOT NULL,
    quantity INT NOT NULL,
    unit_price BIGINT NOT NULL,
    discount BIGINT NOT NULL,
    shipping_fee BIGINT NOT NULL,
    total_price BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,

    country CHAR(2) NOT NULL,
    region VARCHAR(32) NOT NULL,
    warehouse VARCHAR(16) NOT NULL,
    shipping_method VARCHAR(16) NOT NULL,
    delivery_days INT NOT NULL,
    gift_wrap BOOLEAN NOT NULL,
    points_earned INT NOT NULL,
    weight_kg DECIMAL(8,2) NOT NULL,
    volume_l DECIMAL(8,2) NOT NULL,
    coupon_code VARCHAR(32),
    delivery_note VARCHAR(128),
    version INT NOT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,

    INDEX idx_customer_date (customer_id, ordered_on),
    INDEX idx_sku (sku)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 실험 중에는 이 테이블만 비운다.
CREATE TABLE IF NOT EXISTS benchmark_orders LIKE orders;
