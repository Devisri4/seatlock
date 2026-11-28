package com.devisri.seatlock.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    /** A film card on the home page. */
    public record MovieSummary(Long id, String slug, String title, String tagline, List<String> genres, String language,
                               int durationMinutes, String certificate, BigDecimal rating, LocalDate releaseDate,
                               Movie.Status status, String posterStyle) {

        static MovieSummary of(Movie m) {
            return new MovieSummary(m.getId(), m.getSlug(), m.getTitle(), m.getTagline(), CatalogDtos.genres(m), m.getLanguage(),
                    m.getDurationMinutes(), m.getCertificate(), m.getRating(), m.getReleaseDate(), m.getStatus(),
                    m.getPosterStyle());
        }
    }

    /** The film page: details plus every upcoming show, grouped by day and then by cinema. */
    public record MovieDetail(MovieSummary movie, String description, List<ShowDay> days) {
    }

    /** One day (in the cinemas' time zone) with the cinemas showing the film that day. */
    public record ShowDay(LocalDate date, List<CinemaShows> cinemas) {
    }

    public record CinemaShows(Long cinemaId, String name, String area, String city, List<Showtime> showtimes) {
    }

    /** One bookable show: when, which screen, cheapest seat and how many seats are left. */
    public record Showtime(Long showId, Instant startsAt, String screen, int priceFromPaise, long availableSeats,
                           long totalSeats) {
    }

    public record CinemaView(Long id, String name, String area, String city, String address) {

        static CinemaView of(Cinema c) {
            return new CinemaView(c.getId(), c.getName(), c.getArea(), c.getCity(), c.getAddress());
        }
    }

    static List<String> genres(Movie m) {
        return Arrays.stream(m.getGenres().split(",")).map(String::strip).filter(g -> !g.isEmpty()).toList();
    }
}
