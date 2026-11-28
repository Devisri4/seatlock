-- Phase 2 checkout: a booking is created PENDING when the guest enters their details, and only becomes
-- CONFIRMED after a verified payment. Version-1 bookings were paid instantly, so they become CONFIRMED.

ALTER TABLE bookings ADD COLUMN booking_reference VARCHAR(20);
ALTER TABLE bookings ADD COLUMN status VARCHAR(20) DEFAULT 'CONFIRMED' NOT NULL;
ALTER TABLE bookings ADD COLUMN customer_name VARCHAR(80);
ALTER TABLE bookings ADD COLUMN customer_email VARCHAR(120);
ALTER TABLE bookings ADD COLUMN customer_phone VARCHAR(20);
ALTER TABLE bookings ADD COLUMN expires_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE bookings ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE;
-- A permanent copy of what was booked ("12,13" and "F4, F5"). booking_seats rows are deleted when a booking
-- expires (that is what frees the seats), but the booking itself must still say which seats it was for.
ALTER TABLE bookings ADD COLUMN seat_ids VARCHAR(200);
ALTER TABLE bookings ADD COLUMN seat_labels VARCHAR(200);

UPDATE bookings SET booking_reference = CONCAT('SL-V1-', CAST(id AS VARCHAR(12))), updated_at = created_at;

ALTER TABLE bookings ALTER COLUMN booking_reference SET NOT NULL;
ALTER TABLE bookings ALTER COLUMN updated_at SET NOT NULL;
ALTER TABLE bookings ADD CONSTRAINT uq_booking_reference UNIQUE (booking_reference);
ALTER TABLE bookings ADD CONSTRAINT ck_booking_status CHECK (status IN
    ('PENDING', 'CONFIRMED', 'FAILED', 'EXPIRED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'));

-- The expiry job looks for PENDING bookings whose time is up.
CREATE INDEX idx_bookings_status_expires ON bookings (status, expires_at);

-- booking_seats now holds the seats of PENDING and CONFIRMED bookings. Its primary key (seat_id) means a seat
-- can belong to only one active booking at a time; when a booking expires, fails or is cancelled its rows are
-- deleted, which frees the seats.
