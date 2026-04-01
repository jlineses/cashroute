-- V1: Core schema
CREATE TABLE accounts (
    id BIGSERIAL PRIMARY KEY,
    bank_name VARCHAR(100) NOT NULL,
    account_type VARCHAR(20) NOT NULL,
    nickname VARCHAR(100) NOT NULL,
    last_four_digits VARCHAR(4),
    color VARCHAR(7) NOT NULL DEFAULT '#00d4aa',
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE uploads (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    filename VARCHAR(255) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    error_message TEXT,
    uploaded_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    icon VARCHAR(10),
    color VARCHAR(7) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0
);

CREATE TABLE category_rules (
    id BIGSERIAL PRIMARY KEY,
    pattern VARCHAR(255) NOT NULL,
    category_id BIGINT NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
    priority INT NOT NULL DEFAULT 0
);

CREATE TABLE transactions (
    id BIGSERIAL PRIMARY KEY,
    upload_id BIGINT NOT NULL REFERENCES uploads(id) ON DELETE CASCADE,
    account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
    transaction_date DATE NOT NULL,
    transaction_time TIME NOT NULL,
    reference_id VARCHAR(255),
    description TEXT,
    amount NUMERIC(15,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'PHP',
    transaction_type VARCHAR(10) NOT NULL,
    category VARCHAR(50),
    confidence REAL,
    hash_fingerprint VARCHAR(64) NOT NULL,
    duplicate_of_id BIGINT REFERENCES transactions(id),
    duplicate_reviewed BOOLEAN NOT NULL DEFAULT FALSE,
    user_overridden BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE transfer_links (
    id BIGSERIAL PRIMARY KEY,
    debit_transaction_id BIGINT NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    credit_transaction_id BIGINT NOT NULL REFERENCES transactions(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL,
    match_score INT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    reviewed_at TIMESTAMP
);

-- Indexes
CREATE INDEX idx_transactions_account ON transactions(account_id);
CREATE INDEX idx_transactions_date ON transactions(transaction_date);
CREATE INDEX idx_transactions_fingerprint ON transactions(hash_fingerprint);
CREATE INDEX idx_transactions_category ON transactions(category);
CREATE INDEX idx_uploads_account ON uploads(account_id);
CREATE INDEX idx_transfer_links_debit ON transfer_links(debit_transaction_id);
CREATE INDEX idx_transfer_links_credit ON transfer_links(credit_transaction_id);
