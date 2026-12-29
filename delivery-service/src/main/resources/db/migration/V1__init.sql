CREATE TABLE deliveries (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    tracking_number VARCHAR(64) NOT NULL,
    carrier VARCHAR(80) NOT NULL,
    shipping_address VARCHAR(500) NOT NULL,
    status VARCHAR(32) NOT NULL,
    estimated_delivery DATE NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_deliveries_order_id UNIQUE (order_id),
    CONSTRAINT uk_deliveries_tracking UNIQUE (tracking_number)
);

CREATE TABLE delivery_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    delivery_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    location VARCHAR(150) NOT NULL,
    notes VARCHAR(300) NOT NULL,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_delivery_events_delivery FOREIGN KEY (delivery_id) REFERENCES deliveries(id) ON DELETE CASCADE
);
