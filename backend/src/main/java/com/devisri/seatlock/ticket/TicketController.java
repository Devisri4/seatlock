package com.devisri.seatlock.ticket;

import java.time.Duration;

import com.devisri.seatlock.ticket.TicketService.TicketView;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Public ticket lookups by the unguessable ticket reference (what the QR code points to). */
@RestController
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @GetMapping("/api/tickets/{ticketReference}")
    public TicketView ticket(@PathVariable String ticketReference) {
        return service.find(ticketReference);
    }

    @GetMapping(value = "/api/tickets/{ticketReference}/qr.svg", produces = "image/svg+xml")
    public ResponseEntity<String> qr(@PathVariable String ticketReference) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(service.qrSvg(ticketReference));
    }
}
