package com.devisri.seatlock.catalog;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/**
 * The demo catalog: original films and fictional cinemas (no real titles, posters or brands).
 * Every cinema has a big and a small screen; each screen runs four shows a day.
 */
final class DemoCatalog {

    private DemoCatalog() {
    }

    record DemoMovie(String slug, String title, String tagline, String description, String genres, String language,
                     int minutes, String certificate, BigDecimal rating, int releasedDaysAgo, Movie.Status status,
                     String posterStyle) {
    }

    record DemoCinema(String name, String area, String address) {
    }

    /** A row of identical seats. */
    record SeatRow(String label, int seats, String seatType) {
    }

    static final String CITY = "Hyderabad";

    static final List<DemoMovie> MOVIES = List.of(
            new DemoMovie("neon-monsoon", "Neon Monsoon", "One night. One city. No way out.",
                    "When the rains flood Hyderabad's tech district, a night-shift engineer discovers her company is "
                            + "hiding something in its servers. She has until sunrise to get the truth out before the "
                            + "water and the people chasing her catch up.",
                    "Action, Thriller", "Hindi", 142, "UA", rating("8.4"), 12, Movie.Status.NOW_SHOWING, "monsoon"),
            new DemoMovie("orbit-nine", "Orbit Nine", "Nine crew. Eight seats home.",
                    "A research station drifting past Saturn loses its lifeboat in a solar storm. With one seat too "
                            + "few, the crew must decide who stays behind while a quiet saboteur makes the choice harder.",
                    "Sci-Fi, Adventure", "English", 136, "UA", rating("8.7"), 5, Movie.Status.NOW_SHOWING, "orbit"),
            new DemoMovie("the-last-lighthouse", "The Last Lighthouse", "Some lights are kept on for a reason.",
                    "A retired keeper returns to the island he left forty years ago, where the lighthouse still turns "
                            + "every night although nobody lives there. A slow, beautiful mystery about memory and guilt.",
                    "Drama, Mystery", "English", 128, "UA", rating("8.1"), 19, Movie.Status.NOW_SHOWING, "lighthouse"),
            new DemoMovie("chai-and-chaos", "Chai & Chaos", "Three generations. One tiny tea stall.",
                    "Grandpa's legendary tea stall is about to become a coffee chain, unless his grandkids can save "
                            + "it in one festival weekend. Loud, warm and very funny.",
                    "Comedy, Family", "Hindi", 118, "U", rating("7.6"), 26, Movie.Status.NOW_SHOWING, "chai"),
            new DemoMovie("midnight-raga", "Midnight Raga", "Every song has a secret.",
                    "A young violinist in Vijayawada finds an unfinished composition in her teacher's house and sets "
                            + "out to complete it, and to find out why he never played it in public.",
                    "Musical, Romance", "Telugu", 152, "U", rating("8.2"), 8, Movie.Status.NOW_SHOWING, "raga"),
            new DemoMovie("shadows-of-hampi", "Shadows of Hampi", "The ruins remember.",
                    "An archaeologist and a local guide race treasure hunters to a temple vault that only opens on the "
                            + "night of a lunar eclipse. Big, sun-baked adventure.",
                    "Adventure, History", "Telugu", 147, "UA", rating("7.9"), 33, Movie.Status.NOW_SHOWING, "hampi"),
            new DemoMovie("paper-kites", "Paper Kites", "Let your dreams take flight.",
                    "Two siblings build a kite that can carry wishes across the city during Sankranti. An animated "
                            + "story for the whole family.",
                    "Animation, Family", "English", 104, "U", null, -14, Movie.Status.COMING_SOON, "kites"),
            new DemoMovie("the-iron-veil", "The Iron Veil", "Trust no one. Not even yourself.",
                    "A retired agent is pulled back for one last exchange at a border checkpoint, and realises the "
                            + "person she is protecting is the one she was sent to stop.",
                    "Action, Spy", "Tamil", 139, "A", null, -21, Movie.Status.COMING_SOON, "veil"));

    static final List<DemoCinema> CINEMAS = List.of(
            new DemoCinema("Starlight Cinemas", "Hitech City", "4th Floor, Skyline Mall, Hitech City, Hyderabad"),
            new DemoCinema("Moonbeam Multiplex", "Banjara Hills", "Road No. 3, Banjara Hills, Hyderabad"),
            new DemoCinema("Aurora Screens", "Gachibowli", "Lakeview Plaza, Gachibowli, Hyderabad"));

    /** Audi 1: 10 rows; recliners at the back are fewer and wider. */
    static final List<SeatRow> BIG_SCREEN = List.of(
            new SeatRow("A", 14, "STANDARD"), new SeatRow("B", 14, "STANDARD"), new SeatRow("C", 14, "STANDARD"),
            new SeatRow("D", 14, "STANDARD"), new SeatRow("E", 14, "STANDARD"), new SeatRow("F", 14, "STANDARD"),
            new SeatRow("G", 14, "PREMIUM"), new SeatRow("H", 14, "PREMIUM"), new SeatRow("I", 14, "PREMIUM"),
            new SeatRow("J", 8, "RECLINER"));

    /** Audi 2: a smaller room. */
    static final List<SeatRow> SMALL_SCREEN = List.of(
            new SeatRow("A", 12, "STANDARD"), new SeatRow("B", 12, "STANDARD"), new SeatRow("C", 12, "STANDARD"),
            new SeatRow("D", 12, "STANDARD"), new SeatRow("E", 12, "STANDARD"), new SeatRow("F", 12, "PREMIUM"),
            new SeatRow("G", 12, "PREMIUM"), new SeatRow("H", 6, "RECLINER"));

    static final List<LocalTime> SHOW_TIMES = List.of(
            LocalTime.of(10, 30), LocalTime.of(14, 0), LocalTime.of(18, 0), LocalTime.of(21, 30));

    /** Ticket price per seat type, in paise (₹180 / ₹250 / ₹400). */
    static int pricePaise(String seatType) {
        return switch (seatType) {
            case "RECLINER" -> 40_000;
            case "PREMIUM" -> 25_000;
            default -> 18_000;
        };
    }

    private static BigDecimal rating(String value) {
        return new BigDecimal(value);
    }
}
