package com.devisri.seatlock.show;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One performance of an event at a venue and time. */
@Entity
@Table(name = "shows")
public class Show {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String venue;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    /** The film shown; empty only for version-1 shows created before the catalog existed. */
    @Column(name = "movie_id")
    private Long movieId;

    @Column(name = "screen_id")
    private Long screenId;

    protected Show() {
        // for JPA
    }

    public Show(String title, String venue, Instant startsAt) {
        this.title = title;
        this.venue = venue;
        this.startsAt = startsAt;
    }

    /** A catalog show: title and venue are copied for the ticket, so a ticket never changes afterwards. */
    public Show(String title, String venue, Instant startsAt, long movieId, long screenId) {
        this(title, venue, startsAt);
        this.movieId = movieId;
        this.screenId = screenId;
    }

    public Long getMovieId() {
        return movieId;
    }

    public Long getScreenId() {
        return screenId;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getVenue() {
        return venue;
    }

    public Instant getStartsAt() {
        return startsAt;
    }
}
