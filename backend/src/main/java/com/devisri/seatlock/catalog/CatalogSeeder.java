package com.devisri.seatlock.catalog;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.devisri.seatlock.catalog.DemoCatalog.DemoCinema;
import com.devisri.seatlock.catalog.DemoCatalog.DemoMovie;
import com.devisri.seatlock.catalog.DemoCatalog.SeatRow;
import com.devisri.seatlock.show.Show;
import com.devisri.seatlock.show.ShowRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Keeps the demo catalog alive: creates the films, cinemas and screens once, then makes sure every screen
 * has its four daily shows for the next few days. Runs on startup and every night, and only ever adds what
 * is missing, so restarting or running twice changes nothing. Old shows nobody booked are removed.
 */
@Component
@ConditionalOnProperty(name = "seatlock.demo-data.enabled", havingValue = "true", matchIfMissing = true)
public class CatalogSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogSeeder.class);

    private final MovieRepository movies;
    private final CinemaRepository cinemas;
    private final ScreenRepository screens;
    private final ShowRepository shows;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final ZoneId zone;
    private final int days;

    public CatalogSeeder(MovieRepository movies, CinemaRepository cinemas, ScreenRepository screens, ShowRepository shows,
                         JdbcTemplate jdbc, TransactionTemplate transaction, Clock clock,
                         @Value("${seatlock.zone}") ZoneId zone, @Value("${seatlock.demo-data.days:4}") int days) {
        this.movies = movies;
        this.cinemas = cinemas;
        this.screens = screens;
        this.shows = shows;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
        this.zone = zone;
        this.days = days;
    }

    @Override
    public void run(ApplicationArguments args) {
        refresh();
    }

    /** Every night at 00:05 local time: add the new last day, drop old unbooked shows. */
    @Scheduled(cron = "0 5 0 * * *", zone = "${seatlock.zone}")
    public void refresh() {
        transaction.executeWithoutResult(tx -> createCatalogIfEmpty());
        int added = transaction.execute(tx -> addMissingShows());
        int removed = transaction.execute(tx -> removeOldUnbookedShows());
        if (added > 0 || removed > 0) {
            log.info("Catalog: added {} shows, removed {} old ones", added, removed);
        }
    }

    private void createCatalogIfEmpty() {
        if (movies.count() > 0) {
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(zone));
        for (DemoMovie m : DemoCatalog.MOVIES) {
            movies.save(new Movie(m.slug(), m.title(), m.tagline(), m.description(), m.genres(), m.language(),
                    m.minutes(), m.certificate(), m.rating(), today.minusDays(m.releasedDaysAgo()), m.status(),
                    m.posterStyle()));
        }
        for (DemoCinema c : DemoCatalog.CINEMAS) {
            Cinema cinema = cinemas.save(new Cinema(c.name(), c.area(), DemoCatalog.CITY, c.address()));
            addScreen(cinema.getId(), "Audi 1", DemoCatalog.BIG_SCREEN);
            addScreen(cinema.getId(), "Audi 2", DemoCatalog.SMALL_SCREEN);
        }
        log.info("Catalog: created {} films and {} cinemas", DemoCatalog.MOVIES.size(), DemoCatalog.CINEMAS.size());
    }

    private void addScreen(long cinemaId, String name, List<SeatRow> layout) {
        Screen screen = screens.save(new Screen(cinemaId, name));
        List<Object[]> seats = new ArrayList<>();
        for (SeatRow row : layout) {
            for (int number = 1; number <= row.seats(); number++) {
                seats.add(new Object[] {screen.getId(), row.label(), number, row.seatType()});
            }
        }
        jdbc.batchUpdate("insert into screen_seats (screen_id, row_label, seat_number, seat_type) values (?, ?, ?, ?)", seats);
    }

    /**
     * For each of the next {@code days} days and each screen, the four show times; film k of the now-showing list
     * plays in a slot chosen so every film is on in several cinemas at different times.
     */
    private int addMissingShows() {
        List<Movie> playing = movies.findAllByOrderByReleaseDateDescIdAsc().stream()
                .filter(m -> m.getStatus() == Movie.Status.NOW_SHOWING)
                .sorted((a, b) -> a.getSlug().compareTo(b.getSlug()))
                .toList();
        if (playing.isEmpty()) {
            return 0;
        }
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant from = today.atStartOfDay(zone).toInstant();
        Instant to = today.plusDays(days).atStartOfDay(zone).toInstant();
        Set<String> existingKeys = new HashSet<>(); // "screenId@instant" of shows that already exist
        jdbc.query("select screen_id, starts_at from shows where screen_id is not null and starts_at >= ? and starts_at < ?",
                rs -> {
                    existingKeys.add(rs.getLong(1) + "@" + rs.getTimestamp(2).toInstant());
                }, Timestamp.from(from), Timestamp.from(to));

        int added = 0;
        List<Cinema> allCinemas = cinemas.findAllByOrderByNameAsc();
        int screenIndex = 0;
        for (Cinema cinema : allCinemas) {
            for (Screen screen : screens.findByCinemaIdOrderByNameAsc(cinema.getId())) {
                for (int day = 0; day < days; day++) {
                    LocalDate date = today.plusDays(day);
                    for (int slot = 0; slot < DemoCatalog.SHOW_TIMES.size(); slot++) {
                        LocalTime time = DemoCatalog.SHOW_TIMES.get(slot);
                        Instant startsAt = date.atTime(time).atZone(zone).toInstant();
                        if (existingKeys.contains(screen.getId() + "@" + startsAt)) {
                            continue;
                        }
                        Movie movie = playing.get((screenIndex + slot + day) % playing.size());
                        addShow(movie, cinema, screen, startsAt);
                        added++;
                    }
                }
                screenIndex++;
            }
        }
        return added;
    }

    private void addShow(Movie movie, Cinema cinema, Screen screen, Instant startsAt) {
        String venue = cinema.getName() + ", " + cinema.getArea() + " · " + screen.getName();
        Show show = shows.save(new Show(movie.getTitle(), venue, startsAt, movie.getId(), screen.getId()));
        // Every physical seat of the screen becomes a sellable seat of this show, in one statement.
        jdbc.update("""
                insert into seats (show_id, row_label, seat_number, price_paise, seat_type, screen_seat_id)
                select ?, row_label, seat_number,
                       case seat_type when 'RECLINER' then ? when 'PREMIUM' then ? else ? end,
                       seat_type, id
                from screen_seats where screen_id = ?""",
                show.getId(), DemoCatalog.pricePaise("RECLINER"), DemoCatalog.pricePaise("PREMIUM"),
                DemoCatalog.pricePaise("STANDARD"), screen.getId());
    }

    /** Catalog shows that ended over two days ago and that nobody booked are no longer needed. */
    private int removeOldUnbookedShows() {
        Timestamp cutoff = Timestamp.from(clock.instant().minus(Duration.ofDays(2)));
        String old = "select id from shows where movie_id is not null and starts_at < ? "
                + "and id not in (select show_id from bookings)";
        jdbc.update("delete from seats where show_id in (" + old + ")", cutoff);
        return jdbc.update("delete from shows where id in (" + old + ")", cutoff);
    }
}
