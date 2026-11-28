package com.devisri.seatlock.show;

import java.time.Instant;
import java.util.List;

/** What the API sends back. Records keep the JSON shape separate from the database entities. */
public final class ShowDtos {

    private ShowDtos() {
    }

    /** One card in the show list. */
    public record ShowSummary(Long id, String title, String venue, Instant startsAt,
                              long totalSeats, long availableSeats, int priceFromPaise) {
    }

    /**
     * One show with its full seat map, row by row (A, B, C...). {@code movie}, {@code cinema} and {@code screen}
     * are empty for version-1 shows that were created before the catalog existed.
     */
    public record ShowDetail(Long id, String title, String venue, Instant startsAt, MovieBrief movie,
                             CinemaBrief cinema, String screen, List<SeatRow> rows) {
    }

    public record MovieBrief(String slug, String title, String certificate, String language, int durationMinutes,
                             String posterStyle) {
    }

    public record CinemaBrief(String name, String area, String city, String address) {
    }

    public record SeatRow(String label, List<SeatView> seats) {
    }

    /** {@code heldByYou} is true only for the guest who holds the seat; others just see HELD. */
    public record SeatView(Long id, int number, int pricePaise, String seatType, SeatState status, boolean heldByYou) {
    }
}
