CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    is_vip TINYINT NOT NULL DEFAULT 0,
    vip_expire_at VARCHAR(64) NULL,
    daily_summary_count INT NOT NULL DEFAULT 0,
    last_summary_date VARCHAR(32) NULL,
    created_at VARCHAR(64) NOT NULL DEFAULT '1970-01-01T00:00:00Z',
    updated_at VARCHAR(64) NOT NULL DEFAULT '1970-01-01T00:00:00Z',
    UNIQUE KEY uk_users_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS orders (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    amount INT NOT NULL,
    currency VARCHAR(16) NOT NULL DEFAULT 'cny',
    status VARCHAR(32) NOT NULL DEFAULT 'pending',
    plan_type VARCHAR(32) NOT NULL DEFAULT 'monthly',
    stripe_session_id VARCHAR(255) NULL,
    stripe_payment_intent_id VARCHAR(255) NULL,
    paid_at VARCHAR(64) NULL,
    created_at VARCHAR(64) NOT NULL DEFAULT '1970-01-01T00:00:00Z',
    updated_at VARCHAR(64) NOT NULL DEFAULT '1970-01-01T00:00:00Z',
    UNIQUE KEY uk_orders_order_no (order_no),
    UNIQUE KEY uk_orders_stripe_session (stripe_session_id),
    KEY idx_orders_user_id (user_id),
    CONSTRAINT fk_orders_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
