-- ==========================================================================
-- Baseline schema for the e-commerce order management system.
-- Enums are modeled as VARCHAR + CHECK constraints for portability/readability.
-- ==========================================================================

CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    username        VARCHAR(100) NOT NULL UNIQUE,
    password_hash   VARCHAR(255) NOT NULL,
    email           VARCHAR(255) NOT NULL UNIQUE,
    role            VARCHAR(30)  NOT NULL CHECK (role IN ('ADMIN', 'CUSTOMER', 'WAREHOUSE_STAFF')),
    warehouse_id    BIGINT,                       -- only set for WAREHOUSE_STAFF; FK added after warehouses table
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE warehouses (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(150) NOT NULL,
    location    VARCHAR(255),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

ALTER TABLE users
    ADD CONSTRAINT fk_users_warehouse FOREIGN KEY (warehouse_id) REFERENCES warehouses (id);

CREATE TABLE categories (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(150) NOT NULL,
    parent_category_id  BIGINT REFERENCES categories (id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE products (
    id           BIGSERIAL PRIMARY KEY,
    sku          VARCHAR(64)  NOT NULL UNIQUE,
    name         VARCHAR(255) NOT NULL,
    description  TEXT,
    category_id  BIGINT NOT NULL REFERENCES categories (id),
    price        NUMERIC(12, 2) NOT NULL CHECK (price >= 0),
    active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE inventory_items (
    id                 BIGSERIAL PRIMARY KEY,
    product_id         BIGINT NOT NULL REFERENCES products (id),
    warehouse_id       BIGINT NOT NULL REFERENCES warehouses (id),
    quantity_on_hand   INTEGER NOT NULL DEFAULT 0 CHECK (quantity_on_hand >= 0),
    quantity_reserved  INTEGER NOT NULL DEFAULT 0 CHECK (quantity_reserved >= 0),
    CONSTRAINT uq_inventory_product_warehouse UNIQUE (product_id, warehouse_id),
    CONSTRAINT chk_inventory_reserved_le_on_hand CHECK (quantity_reserved <= quantity_on_hand)
);

CREATE TABLE carts (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES users (id),
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CHECKED_OUT', 'ABANDONED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
    id          BIGSERIAL PRIMARY KEY,
    cart_id     BIGINT NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
    product_id  BIGINT NOT NULL REFERENCES products (id),
    quantity    INTEGER NOT NULL CHECK (quantity > 0),
    CONSTRAINT uq_cart_product UNIQUE (cart_id, product_id)
);

CREATE TABLE discounts (
    id                  BIGSERIAL PRIMARY KEY,
    code                VARCHAR(50) NOT NULL UNIQUE,
    type                VARCHAR(20) NOT NULL CHECK (type IN ('PERCENTAGE', 'FIXED_AMOUNT')),
    value               NUMERIC(12, 2) NOT NULL CHECK (value > 0),
    min_order_value     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    valid_from          TIMESTAMPTZ NOT NULL,
    valid_to            TIMESTAMPTZ NOT NULL,
    usage_limit         INTEGER,
    per_customer_limit  INTEGER,
    active              BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_discount_validity CHECK (valid_to > valid_from)
);

CREATE TABLE tax_rules (
    id           BIGSERIAL PRIMARY KEY,
    category_id  BIGINT UNIQUE REFERENCES categories (id), -- NULL = default/global rate
    rate         NUMERIC(5, 4) NOT NULL CHECK (rate >= 0 AND rate <= 1)
);

CREATE TABLE orders (
    id               BIGSERIAL PRIMARY KEY,
    customer_id      BIGINT NOT NULL REFERENCES users (id),
    status           VARCHAR(20) NOT NULL CHECK (status IN
        ('PLACED', 'CONFIRMED', 'PACKED', 'SHIPPED', 'DELIVERED', 'RETURNED', 'CANCELLED')),
    subtotal         NUMERIC(12, 2) NOT NULL,
    discount_id      BIGINT REFERENCES discounts (id),
    discount_amount  NUMERIC(12, 2) NOT NULL DEFAULT 0,
    tax_amount       NUMERIC(12, 2) NOT NULL DEFAULT 0,
    total_amount     NUMERIC(12, 2) NOT NULL,
    shipping_address TEXT NOT NULL,
    version          BIGINT NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE discount_redemptions (
    id           BIGSERIAL PRIMARY KEY,
    discount_id  BIGINT NOT NULL REFERENCES discounts (id),
    customer_id  BIGINT NOT NULL REFERENCES users (id),
    order_id     BIGINT NOT NULL REFERENCES orders (id),
    redeemed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE shipments (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT NOT NULL REFERENCES orders (id),
    warehouse_id     BIGINT NOT NULL REFERENCES warehouses (id),
    status           VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PACKED', 'SHIPPED', 'DELIVERED')),
    tracking_number  VARCHAR(100),
    packed_at        TIMESTAMPTZ,
    shipped_at       TIMESTAMPTZ,
    delivered_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shipment_order_warehouse UNIQUE (order_id, warehouse_id)
);

CREATE TABLE order_items (
    id                    BIGSERIAL PRIMARY KEY,
    order_id              BIGINT NOT NULL REFERENCES orders (id),
    product_id            BIGINT NOT NULL REFERENCES products (id),
    warehouse_id          BIGINT NOT NULL REFERENCES warehouses (id),
    shipment_id           BIGINT REFERENCES shipments (id), -- populated async, post-commit
    product_name_snapshot VARCHAR(255) NOT NULL,
    product_sku_snapshot  VARCHAR(64) NOT NULL,
    unit_price_snapshot   NUMERIC(12, 2) NOT NULL,
    quantity              INTEGER NOT NULL CHECK (quantity > 0),
    line_total            NUMERIC(12, 2) NOT NULL,
    status                VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN
        ('ACTIVE', 'RETURN_REQUESTED', 'RETURNED')),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE order_status_history (
    id           BIGSERIAL PRIMARY KEY,
    order_id     BIGINT NOT NULL REFERENCES orders (id),
    from_status  VARCHAR(20),
    to_status    VARCHAR(20) NOT NULL,
    changed_by   BIGINT REFERENCES users (id),
    changed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    notes        VARCHAR(500)
);

CREATE TABLE payments (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT NOT NULL UNIQUE REFERENCES orders (id),
    amount           NUMERIC(12, 2) NOT NULL,
    amount_refunded  NUMERIC(12, 2) NOT NULL DEFAULT 0,
    status           VARCHAR(20) NOT NULL CHECK (status IN
        ('PENDING', 'CAPTURED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    method           VARCHAR(30) NOT NULL,
    transaction_ref  VARCHAR(100),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE return_requests (
    id             BIGSERIAL PRIMARY KEY,
    order_item_id  BIGINT NOT NULL REFERENCES order_items (id),
    customer_id    BIGINT NOT NULL REFERENCES users (id),
    quantity       INTEGER NOT NULL CHECK (quantity > 0),
    reason         VARCHAR(500) NOT NULL,
    status         VARCHAR(20) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN
        ('REQUESTED', 'APPROVED', 'REJECTED', 'REFUNDED')),
    requested_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_at     TIMESTAMPTZ,
    decided_by     BIGINT REFERENCES users (id)
);

CREATE TABLE refunds (
    id                 BIGSERIAL PRIMARY KEY,
    return_request_id  BIGINT NOT NULL UNIQUE REFERENCES return_requests (id),
    amount             NUMERIC(12, 2) NOT NULL,
    status             VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED')),
    processed_at       TIMESTAMPTZ
);

CREATE TABLE notifications (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES users (id),
    order_id     BIGINT REFERENCES orders (id),
    type         VARCHAR(50) NOT NULL,
    channel      VARCHAR(20) NOT NULL DEFAULT 'EMAIL',
    payload      TEXT NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'SENT' CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE audit_logs (
    id           BIGSERIAL PRIMARY KEY,
    entity_type  VARCHAR(50) NOT NULL,
    entity_id    BIGINT NOT NULL,
    action       VARCHAR(50) NOT NULL,
    performed_by BIGINT REFERENCES users (id),
    performed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    details      TEXT
);

CREATE INDEX idx_products_category ON products (category_id);
CREATE INDEX idx_inventory_product ON inventory_items (product_id);
CREATE INDEX idx_inventory_warehouse ON inventory_items (warehouse_id);
CREATE INDEX idx_cart_items_cart ON cart_items (cart_id);
CREATE INDEX idx_orders_customer ON orders (customer_id);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_shipments_order ON shipments (order_id);
CREATE INDEX idx_shipments_warehouse ON shipments (warehouse_id);
CREATE INDEX idx_return_requests_order_item ON return_requests (order_item_id);
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
