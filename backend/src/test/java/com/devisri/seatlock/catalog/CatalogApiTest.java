package com.devisri.seatlock.catalog;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.StreamSupport;

import com.devisri.seatlock.show.ShowRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import static com.devisri.seatlock.FixedClock.NOW;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The cinema catalog over HTTP, with the demo catalog the seeder creates on startup.
 * "Now" is 2030-01-01T00:00Z = 05:30 in India, so all four of today's shows are still ahead.
 * Runs on H2 ({@link H2CatalogApiTest}) and on real Postgres ({@link PostgresCatalogApiTest}, CI).
 */
abstract class CatalogApiTest {

    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    static final int SCREENS = 6;
    static final int SHOWS_PER_SCREEN_PER_DAY = 4;
    static final int DAYS = 4;

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private MovieRepository movies;

    @Autowired
    private CinemaRepository cinemas;

    @Autowired
    private ScreenRepository screens;

    @Autowired
    private ShowRepository shows;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void listsSixFilmsNowShowingAndTwoComingSoon() {
        List<JsonNode> all = list("/api/movies");

        assertThat(all).hasSize(8);
        assertThat(all).filteredOn(m -> m.get("status").asText().equals("NOW_SHOWING")).hasSize(6);
        assertThat(all).filteredOn(m -> m.get("status").asText().equals("COMING_SOON"))
                .extracting(m -> m.get("title").asText()).containsExactlyInAnyOrder("Paper Kites", "The Iron Veil");
        JsonNode orbit = all.stream().filter(m -> m.get("slug").asText().equals("orbit-nine")).findFirst().orElseThrow();
        assertThat(orbit.get("genres")).extracting(JsonNode::asText).containsExactly("Sci-Fi", "Adventure");
        assertThat(orbit.get("rating").decimalValue()).isEqualByComparingTo("8.7");
    }

    @Test
    void filmsCanBeSearchedAndFiltered() {
        assertThat(titles("/api/movies?q=ORBIT")).containsExactly("Orbit Nine");
        assertThat(titles("/api/movies?genre=comedy")).containsExactly("Chai & Chaos");
        assertThat(titles("/api/movies?language=Telugu")).containsExactlyInAnyOrder("Midnight Raga", "Shadows of Hampi");
        assertThat(titles("/api/movies?q=nothing-like-this")).isEmpty();
    }

    @Test
    void aFilmPageListsItsShowsByDayAndCinemaWithSeatsLeft() {
        JsonNode film = rest.getForObject("/api/movies/neon-monsoon", JsonNode.class);

        assertThat(film.get("movie").get("title").asText()).isEqualTo("Neon Monsoon");
        assertThat(film.get("description").asText()).contains("Hyderabad");
        List<JsonNode> days = StreamSupport.stream(film.get("days").spliterator(), false).toList();
        assertThat(days).extracting(d -> LocalDate.parse(d.get("date").asText()))
                .containsExactly(LocalDate.parse("2030-01-01"), LocalDate.parse("2030-01-02"),
                        LocalDate.parse("2030-01-03"), LocalDate.parse("2030-01-04"));
        JsonNode firstShow = days.get(0).get("cinemas").get(0).get("showtimes").get(0);
        assertThat(firstShow.get("totalSeats").asLong()).isIn(134L, 90L); // big or small screen
        assertThat(firstShow.get("availableSeats").asLong()).isEqualTo(firstShow.get("totalSeats").asLong());
        assertThat(firstShow.get("priceFromPaise").asInt()).isEqualTo(18_000);
        assertThat(firstShow.get("screen").asText()).startsWith("Audi ");
    }

    @Test
    void comingSoonFilmsHaveNoShowsYet() {
        assertThat(rest.getForObject("/api/movies/paper-kites", JsonNode.class).get("days")).isEmpty();
    }

    @Test
    void anUnknownFilmIsA404() {
        ResponseEntity<JsonNode> response = rest.getForEntity("/api/movies/no-such-film", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().get("detail").asText()).isEqualTo("Movie 'no-such-film' not found");
    }

    @Test
    void listsTheThreeCinemas() {
        assertThat(list("/api/cinemas")).extracting(c -> c.get("name").asText())
                .containsExactly("Aurora Screens", "Moonbeam Multiplex", "Starlight Cinemas");
    }

    @Test
    void aShowPageKnowsItsFilmCinemaScreenAndSeatTypes() {
        long showId = jdbc.queryForObject("""
                select min(sh.id) from shows sh join screens sc on sc.id = sh.screen_id
                where sc.name = 'Audi 1'""", Long.class);

        JsonNode show = rest.getForObject("/api/shows/" + showId, JsonNode.class);

        assertThat(show.get("movie").get("slug").asText()).isNotBlank();
        assertThat(show.get("cinema").get("city").asText()).isEqualTo("Hyderabad");
        assertThat(show.get("screen").asText()).isEqualTo("Audi 1");
        assertThat(show.get("rows")).hasSize(10);
        JsonNode recliners = show.get("rows").get(9);
        assertThat(recliners.get("label").asText()).isEqualTo("J");
        assertThat(recliners.get("seats")).hasSize(8).allSatisfy(seat -> {
            assertThat(seat.get("seatType").asText()).isEqualTo("RECLINER");
            assertThat(seat.get("pricePaise").asInt()).isEqualTo(40_000);
        });
    }

    @Test
    void theCatalogStartsWithFourDaysOfShows() {
        assertThat(shows.count()).isEqualTo(SCREENS * SHOWS_PER_SCREEN_PER_DAY * DAYS);
        assertThat(jdbc.queryForObject("select count(*) from seats", Integer.class))
                .isEqualTo(3 * (134 + 90) * SHOWS_PER_SCREEN_PER_DAY * DAYS);
    }

    @Test
    void refreshingAgainAddsNothing() {
        seederAt(Clock.fixed(NOW, ZoneOffset.UTC)).refresh();

        assertThat(shows.count()).isEqualTo(SCREENS * SHOWS_PER_SCREEN_PER_DAY * DAYS);
    }

    @Test
    void eachNightANewDayIsAddedAndOldUnbookedShowsAreRemoved() {
        try {
            seederAt(Clock.fixed(NOW.plus(Duration.ofDays(1)), ZoneOffset.UTC)).refresh();
            assertThat(shows.count()).as("one new day").isEqualTo(SCREENS * SHOWS_PER_SCREEN_PER_DAY * (DAYS + 1));

            seederAt(Clock.fixed(NOW.plus(Duration.ofDays(4)), ZoneOffset.UTC)).refresh();

            assertThat(jdbc.queryForObject("select min(starts_at) from shows", java.sql.Timestamp.class).toInstant())
                    .as("shows that ended over two days ago are gone").isAfter(NOW.plus(Duration.ofDays(1)));
            assertThat(movies.count()).as("the films stay").isEqualTo(8);
        } finally {
            // Put the catalog back as the other tests expect it. (On H2 each context has its own database, but the
            // Postgres container is shared, so leftovers would show up in the next test.)
            jdbc.update("delete from seats");
            jdbc.update("delete from shows");
            seederAt(Clock.fixed(NOW, ZoneOffset.UTC)).refresh();
        }
    }

    private CatalogSeeder seederAt(Clock clock) {
        return new CatalogSeeder(movies, cinemas, screens, shows, jdbc, transaction, clock, INDIA, DAYS);
    }

    private List<JsonNode> list(String url) {
        return StreamSupport.stream(rest.getForObject(url, JsonNode.class).spliterator(), false).toList();
    }

    private List<String> titles(String url) {
        return list(url).stream().map(m -> m.get("title").asText()).toList();
    }
}
