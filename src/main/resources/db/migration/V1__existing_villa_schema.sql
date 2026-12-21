-- Users table
CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    full_name VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    phone_number VARCHAR(20),
    role VARCHAR(50) NOT NULL,
    villa_id BIGINT,
    invite_token VARCHAR(255) UNIQUE,
    invite_expires_at TIMESTAMP,
    invite_accepted_at TIMESTAMP,
    is_active BOOLEAN DEFAULT true,
    push_token VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Villas table
CREATE TABLE IF NOT EXISTS villas (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    property_type VARCHAR(50) DEFAULT 'VILLA',
    property_number VARCHAR(100),
    region VARCHAR(100),
    whatsapp_link VARCHAR(500),
    location VARCHAR(255),
    description TEXT,
    total_apartments INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT true,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Apartments table
CREATE TABLE IF NOT EXISTS apartments (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL,
    apartment_number VARCHAR(50) NOT NULL,
    owner_name VARCHAR(255),
    tenant_name VARCHAR(255),
    phone_number VARCHAR(20),
    email VARCHAR(255),
    status VARCHAR(50) DEFAULT 'ACTIVE',
    opening_balance DECIMAL(10, 2) DEFAULT 0,
    current_balance DECIMAL(10, 2) DEFAULT 0,
    apartment_type VARCHAR(50),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id)
);

-- Payment categories table
CREATE TABLE IF NOT EXISTS payment_categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    is_active BOOLEAN DEFAULT true
);

-- Payments table
CREATE TABLE IF NOT EXISTS payments (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL,
    apartment_id BIGINT,
    category_id BIGINT NOT NULL,
    amount DECIMAL(10, 2),
    payment_date DATE,
    payment_method VARCHAR(50),
    reference_number VARCHAR(100),
    status VARCHAR(50) DEFAULT 'PENDING',
    notes TEXT,
    is_split BOOLEAN DEFAULT false,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id),
    FOREIGN KEY (apartment_id) REFERENCES apartments(id),
    FOREIGN KEY (category_id) REFERENCES payment_categories(id)
);

-- Expense categories table
CREATE TABLE IF NOT EXISTS expense_categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    is_active BOOLEAN DEFAULT true
);

-- Expenses table
CREATE TABLE IF NOT EXISTS expenses (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL,
    apartment_id BIGINT,
    category_id BIGINT NOT NULL,
    description TEXT NOT NULL,
    amount DECIMAL(10, 2),
    expense_date DATE,
    is_split BOOLEAN DEFAULT false,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id),
    FOREIGN KEY (apartment_id) REFERENCES apartments(id),
    FOREIGN KEY (category_id) REFERENCES expense_categories(id)
);

-- Recurring expense templates table
CREATE TABLE IF NOT EXISTS recurring_expense_templates (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL,
    apartment_id BIGINT,
    category_id BIGINT NOT NULL,
    template_name VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    day_of_month INTEGER NOT NULL,
    is_active BOOLEAN DEFAULT true,
    last_generated_for_month VARCHAR(7),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id),
    FOREIGN KEY (apartment_id) REFERENCES apartments(id),
    FOREIGN KEY (category_id) REFERENCES expense_categories(id)
);

-- Vendors table
CREATE TABLE IF NOT EXISTS vendors (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    contact_person VARCHAR(255),
    email VARCHAR(255),
    phone_number VARCHAR(20),
    address TEXT,
    service_type VARCHAR(100),
    is_active BOOLEAN DEFAULT true
);

-- Service requests table
CREATE TABLE IF NOT EXISTS service_requests (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL,
    apartment_id BIGINT,
    description TEXT NOT NULL,
    vendor_id BIGINT,
    status VARCHAR(50) DEFAULT 'OPEN',
    notes TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id),
    FOREIGN KEY (apartment_id) REFERENCES apartments(id),
    FOREIGN KEY (vendor_id) REFERENCES vendors(id)
);

-- Activity logs table
CREATE TABLE IF NOT EXISTS activity_logs (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    action VARCHAR(255) NOT NULL,
    details TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id)
);

-- Notifications table
CREATE TABLE IF NOT EXISTS notifications (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    type VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    reference_id BIGINT,
    is_read BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (villa_id) REFERENCES villas(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- Create indexes
CREATE INDEX IF NOT EXISTS idx_apartments_villa_id ON apartments(villa_id);
CREATE INDEX IF NOT EXISTS idx_payments_villa_id ON payments(villa_id);
CREATE INDEX IF NOT EXISTS idx_payments_apartment_id ON payments(apartment_id);
CREATE INDEX IF NOT EXISTS idx_expenses_villa_id ON expenses(villa_id);
CREATE INDEX IF NOT EXISTS idx_expenses_apartment_id ON expenses(apartment_id);
CREATE INDEX IF NOT EXISTS idx_recurring_expense_templates_villa_id ON recurring_expense_templates(villa_id);
CREATE INDEX IF NOT EXISTS idx_recurring_expense_templates_active ON recurring_expense_templates(is_active);
CREATE INDEX IF NOT EXISTS idx_service_requests_villa_id ON service_requests(villa_id);
CREATE INDEX IF NOT EXISTS idx_activity_logs_user_id ON activity_logs(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_villa_id ON notifications(villa_id);
CREATE INDEX IF NOT EXISTS idx_notifications_is_read ON notifications(is_read);
CREATE INDEX IF NOT EXISTS idx_notifications_created_at ON notifications(created_at DESC);

ALTER TABLE users ADD COLUMN IF NOT EXISTS subscription_expires_at TIMESTAMP;
ALTER TABLE users ADD COLUMN IF NOT EXISTS max_viewers INTEGER DEFAULT 5;
ALTER TABLE villas ADD COLUMN IF NOT EXISTS logo_data BYTEA;
ALTER TABLE villas ADD COLUMN IF NOT EXISTS logo_content_type VARCHAR(100);
ALTER TABLE payments ALTER COLUMN apartment_id DROP NOT NULL;
CREATE TABLE IF NOT EXISTS app_branding (
    id BIGINT PRIMARY KEY, logo_data BYTEA, logo_content_type VARCHAR(100), updated_at TIMESTAMP
);

ALTER TABLE vendors ADD COLUMN IF NOT EXISTS region VARCHAR(255);
ALTER TABLE users ALTER COLUMN id TYPE BIGINT;
ALTER TABLE villas ALTER COLUMN id TYPE BIGINT;
ALTER TABLE apartments ALTER COLUMN id TYPE BIGINT;
ALTER TABLE payment_categories ALTER COLUMN id TYPE BIGINT;
ALTER TABLE payments ALTER COLUMN id TYPE BIGINT;
ALTER TABLE expense_categories ALTER COLUMN id TYPE BIGINT;
ALTER TABLE expenses ALTER COLUMN id TYPE BIGINT;
ALTER TABLE recurring_expense_templates ALTER COLUMN id TYPE BIGINT;
ALTER TABLE vendors ALTER COLUMN id TYPE BIGINT;
ALTER TABLE service_requests ALTER COLUMN id TYPE BIGINT;
ALTER TABLE activity_logs ALTER COLUMN id TYPE BIGINT;
ALTER TABLE notifications ALTER COLUMN id TYPE BIGINT;
