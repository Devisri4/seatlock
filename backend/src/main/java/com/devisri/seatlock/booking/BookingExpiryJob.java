package com.devisri.seatlock.booking;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Redis forgets a lock by itself, but the database doesn't: an unpaid PENDING booking still owns its seats until
 * this job marks it EXPIRED. It runs every 15 seconds and is idempotent: each booking is expired by one conditional
 * update, so running twice (or on two servers) changes nothing the second time. A payment that arrives later is
 * refunded by the payment code.
 */
@Component
public class BookingExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryJob.class);

    private final JdbcTemplate jdbc;
    private final BookingRepository bookings;
    private final BookingLifecycle lifecycle;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public BookingExpiryJob(JdbcTemplate jdbc, BookingRepository bookings, BookingLifecycle lifecycle,
                            TransactionTemplate transaction, Clock clock) {
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.lifecycle = lifecycle;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** Returns how many bookings this run expired. */
    @Scheduled(fixedDelayString = "${seatlock.bookings.expiry-check-interval:15s}", initialDelayString = "10s")
    public int expireOverdue() {
        List<Long> overdue = jdbc.queryForList(
                "select id from bookings where status = 'PENDING' and expires_at <= ?", Long.class,
                Timestamp.from(clock.instant()));
        int expired = 0;
        for (Long id : overdue) {
            boolean closed = Boolean.TRUE.equals(transaction.execute(tx ->
                    lifecycle.close(id, BookingStatus.EXPIRED, EnumSet.of(BookingStatus.PENDING))));
            if (closed) {
                lifecycle.afterClosed(bookings.findById(id).orElseThrow());
                expired++;
            }
        }
        if (expired > 0) {
            log.info("Expired {} unpaid bookings", expired);
        }
        return expired;
    }
}
