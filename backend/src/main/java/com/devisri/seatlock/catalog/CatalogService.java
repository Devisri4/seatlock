package com.devisri.seatlock.catalog;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.devisri.seatlock.catalog.CatalogDtos.CinemaShows;
import com.devisri.seatlock.catalog.CatalogDtos.CinemaView;
import com.devisri.seatlock.catalog.CatalogDtos.MovieDetail;
import com.devisri.seatlock.catalog.CatalogDtos.MovieSummary;
import com.devisri.seatlock.catalog.CatalogDtos.ShowDay;
import com.devisri.seatlock.catalog.CatalogDtos.Showtime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

@Service
@Transactional(readOnly = true)
public class CatalogService {

    private final MovieRepository movies;
    private final CinemaRepository cinemas;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final ZoneId zone;

    public CatalogService(MovieRepository movies, CinemaRepository cinemas, JdbcTemplate jdbc, Clock clock,
                          @Value("${seatlock.zone}") ZoneId zone) {
        this.movies = movies;
        this.cinemas = cinemas;
        this.jdbc = jdbc;
        this.clock = clock;
        this.zone = zone;
    }

    /** All films, newest first. Optional filters: words in the title, a genre, a language (all case-insensitive). */
    public List<MovieSummary> movies(String query, String genre, String language) {
        return movies.findAllByOrderByReleaseDateDescIdAsc().stream()
                .filter(m -> blank(query) || lower(m.getTitle()).contains(lower(query).strip()))
                .filter(m -> blank(genre) || CatalogDtos.genres(m).stream().anyMatch(g -> g.equalsIgnoreCase(genre.strip())))
                .filter(m -> blank(language) || m.getLanguage().equalsIgnoreCase(language.strip()))
                .map(MovieSummary::of)
                .toList();
    }

    /** A film with all its shows that haven't started yet, grouped by local day and cinema, earliest first. */
    public MovieDetail movie(String slug) {
        Movie movie = movies.findBySlug(slug).orElseThrow(() -> new ErrorResponseException(HttpStatus.NOT_FOUND,
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Movie '" + slug + "' not found"), null));

        // One query for every show of the film with its cinema, screen and seat counts.
        record Row(long showId, Instant startsAt, String screen, long cinemaId, String cinema, String area, String city,
                   int priceFrom, long available, long total) {
        }
        List<Row> rows = jdbc.query("""
                select sh.id, sh.starts_at, sc.name, c.id, c.name, c.area, c.city,
                       min(se.price_paise), sum(case when se.status = 'AVAILABLE' then 1 else 0 end), count(se.id)
                from shows sh
                join screens sc on sc.id = sh.screen_id
                join cinemas c on c.id = sc.cinema_id
                join seats se on se.show_id = sh.id
                where sh.movie_id = ? and sh.starts_at > ?
                group by sh.id, sh.starts_at, sc.name, c.id, c.name, c.area, c.city
                order by sh.starts_at, c.name""",
                (rs, i) -> new Row(rs.getLong(1), rs.getTimestamp(2).toInstant(), rs.getString(3), rs.getLong(4),
                        rs.getString(5), rs.getString(6), rs.getString(7), rs.getInt(8), rs.getLong(9), rs.getLong(10)),
                movie.getId(), Timestamp.from(clock.instant()));

        Map<LocalDate, Map<Long, List<Row>>> byDayAndCinema = new LinkedHashMap<>();
        for (Row row : rows) {
            byDayAndCinema.computeIfAbsent(row.startsAt().atZone(zone).toLocalDate(), d -> new LinkedHashMap<>())
                    .computeIfAbsent(row.cinemaId(), c -> new ArrayList<>())
                    .add(row);
        }
        List<ShowDay> days = byDayAndCinema.entrySet().stream().map(day -> new ShowDay(day.getKey(),
                day.getValue().values().stream()
                        .map(list -> {
                            Row first = list.get(0);
                            return new CinemaShows(first.cinemaId(), first.cinema(), first.area(), first.city(),
                                    list.stream().map(r -> new Showtime(r.showId(), r.startsAt(), r.screen(),
                                            r.priceFrom(), r.available(), r.total())).toList());
                        })
                        .sorted((a, b) -> a.name().compareTo(b.name()))
                        .toList()))
                .toList();
        return new MovieDetail(MovieSummary.of(movie), movie.getDescription(), days);
    }

    public List<CinemaView> cinemas() {
        return cinemas.findAllByOrderByNameAsc().stream().map(CinemaView::of).toList();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT);
    }
}
