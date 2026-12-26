CREATE TABLE IF NOT EXISTS coupon_issue (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    coupon_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    INDEX idx_coupon_member (coupon_id, member_id)
);
