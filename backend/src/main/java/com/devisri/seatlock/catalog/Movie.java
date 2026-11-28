package com.devisri.seatlock.catalog;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A film in the catalog. Posters are drawn by the page from {@code posterStyle} (original art, no copyrighted posters). */
@Entity
@Table(name = "movies")
public class Movie {

    public enum Status { NOW_SHOWING, COMING_SOON }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String slug;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String tagline;

    @Column(nullable = false)
    private String description;

    /** Comma-separated, e.g. "Action, Thriller". */
    @Column(nullable = false)
    private String genres;

    @Column(nullable = false)
    private String language;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(nullable = false)
    private String certificate;

    /** Out of 10; empty for films not released yet. */
    private BigDecimal rating;

    @Column(name = "release_date", nullable = false)
    private LocalDate releaseDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "poster_style", nullable = false)
    private String posterStyle;

    protected Movie() {
        // for JPA
    }

    public Movie(String slug, String title, String tagline, String description, String genres, String language,
                 int durationMinutes, String certificate, BigDecimal rating, LocalDate releaseDate, Status status,
                 String posterStyle) {
        this.slug = slug;
        this.title = title;
        this.tagline = tagline;
        this.description = description;
        this.genres = genres;
        this.language = language;
        this.durationMinutes = durationMinutes;
        this.certificate = certificate;
        this.rating = rating;
        this.releaseDate = releaseDate;
        this.status = status;
        this.posterStyle = posterStyle;
    }

    public Long getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getTitle() {
        return title;
    }

    public String getTagline() {
        return tagline;
    }

    public String getDescription() {
        return description;
    }

    public String getGenres() {
        return genres;
    }

    public String getLanguage() {
        return language;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public String getCertificate() {
        return certificate;
    }

    public BigDecimal getRating() {
        return rating;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public Status getStatus() {
        return status;
    }

    public String getPosterStyle() {
        return posterStyle;
    }
}
