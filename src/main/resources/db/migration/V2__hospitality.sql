CREATE TABLE guests (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL REFERENCES villas(id),
    name VARCHAR(255) NOT NULL, email VARCHAR(255) NOT NULL,
    phone VARCHAR(255), country VARCHAR(255), notes VARCHAR(4000), created_at TIMESTAMP
);
CREATE UNIQUE INDEX guests_property_email ON guests(villa_id, lower(email));
CREATE TABLE bookings (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL REFERENCES villas(id),
    apartment_id BIGINT NOT NULL REFERENCES apartments(id),
    guest_id BIGINT NOT NULL REFERENCES guests(id),
    check_in DATE NOT NULL, check_out DATE NOT NULL,
    status VARCHAR(255) NOT NULL,
    total NUMERIC(10,2) NOT NULL CHECK (total > 0),
    notes VARCHAR(4000), created_at TIMESTAMP,
    CHECK (check_out > check_in),
    CHECK (status IN ('PENDING','CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED'))
);
CREATE INDEX bookings_unit_dates ON bookings(apartment_id, check_in, check_out);
CREATE INDEX bookings_property ON bookings(villa_id);
CREATE TABLE documents (
    id BIGSERIAL PRIMARY KEY,
    villa_id BIGINT NOT NULL REFERENCES villas(id),
    title VARCHAR(255) NOT NULL, type VARCHAR(255), link VARCHAR(2000),
    renewal_date DATE, notes VARCHAR(4000), updated_at TIMESTAMP
);
CREATE INDEX documents_property ON documents(villa_id);
ALTER TABLE payments ADD COLUMN booking_id BIGINT REFERENCES bookings(id);
CREATE INDEX payments_booking ON payments(booking_id);
