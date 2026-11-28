package com.devisri.seatlock.booking;

/**
 * The life of a booking:
 * <pre>
 * PENDING ──verified payment, in time──► CONFIRMED
 *    │──time ran out (expiry job)──────► EXPIRED
 *    │──guest gave up──────────────────► CANCELLED
 *    └──payment arrives too late────────► REFUND_PENDING ──refund done──► REFUNDED
 * </pre>
 * Only PENDING and CONFIRMED bookings own seats (rows in booking_seats). FAILED is kept for completeness:
 * a failed payment attempt leaves the booking PENDING so the guest can simply try again.
 */
public enum BookingStatus {
    PENDING,
    CONFIRMED,
    FAILED,
    EXPIRED,
    CANCELLED,
    REFUND_PENDING,
    REFUNDED
}
