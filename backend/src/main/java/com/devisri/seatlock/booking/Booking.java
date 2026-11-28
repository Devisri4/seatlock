package com.devisri.seatlock.booking;

import java.time.Instant;
import java.util.Set;
import java.util.TreeSet;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * A guest's booking of one or more seats of one show. Status changes are done with conditional SQL updates in
 * {@link BookingService} and the payment code ("... WHERE status = 'PENDING'"), so two requests can never both
 * move the same booking on; this entity is for creating and reading bookings.
 */
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_reference", nullable = false)
    private String reference;

    @Column(name = "show_id", nullable = false)
    private Long showId;

    @Column(name = "guest_id", nullable = false)
    private String guestId;

    /** Unique in the database: the same key can never create a second booking. */
    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;

    @Column(name = "customer_name")
    private String customerName;

    @Column(name = "customer_email")
    private String customerEmail;

    @Column(name = "customer_phone")
    private String customerPhone;

    @Column(name = "total_paise", nullable = false)
    private int totalPaise;

    /** When an unpaid booking stops holding its seats. Empty for version-1 bookings, which were paid at once. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Permanent copy of the booked seat ids, sorted ("12,13"); empty for version-1 bookings. */
    @Column(name = "seat_ids")
    private String bookedSeatIds;

    /** Permanent copy of the seat labels ("F4, F5"); empty for version-1 bookings. */
    @Column(name = "seat_labels")
    private String seatLabels;

    /** Rows in booking_seats, whose primary key is seat_id: a seat can be in only one active booking. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "booking_seats", joinColumns = @JoinColumn(name = "booking_id"))
    @Column(name = "seat_id")
    private Set<Long> seatIds = new TreeSet<>();

    protected Booking() {
        // for JPA
    }

    /** A new PENDING booking, waiting for payment until {@code expiresAt}. */
    public Booking(String reference, long showId, String guestId, String idempotencyKey, Customer customer,
                   int totalPaise, Instant createdAt, Instant expiresAt, Set<Long> seatIds, String seatLabels) {
        this.reference = reference;
        this.showId = showId;
        this.guestId = guestId;
        this.idempotencyKey = idempotencyKey;
        this.status = BookingStatus.PENDING;
        this.customerName = customer.name();
        this.customerEmail = customer.email();
        this.customerPhone = customer.phone();
        this.totalPaise = totalPaise;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.expiresAt = expiresAt;
        this.seatIds = new TreeSet<>(seatIds);
        this.bookedSeatIds = canonical(seatIds);
        this.seatLabels = seatLabels;
    }

    /** "12,13": the seat ids in one sortable, comparable string. */
    public static String canonical(Set<Long> seatIds) {
        return new TreeSet<>(seatIds).stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    public String getBookedSeatIds() {
        return bookedSeatIds;
    }

    public String getSeatLabels() {
        return seatLabels;
    }

    /** The details a guest gives at checkout (no account). */
    public record Customer(String name, String email, String phone) {
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Long getShowId() {
        return showId;
    }

    public String getGuestId() {
        return guestId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public int getTotalPaise() {
        return totalPaise;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Set<Long> getSeatIds() {
        return seatIds;
    }
}
