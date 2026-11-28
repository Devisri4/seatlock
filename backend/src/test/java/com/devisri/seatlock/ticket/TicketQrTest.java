package com.devisri.seatlock.ticket;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TicketQrTest {

    @Test
    void theQrCodeLinksToThePublicTicketPage() {
        TicketService tickets = new TicketService(null, null, null, "https://seatlock-lake.vercel.app/");

        assertThat(tickets.qrContent("TKT-AAAA-BBBB-CCCC")).isEqualTo("https://seatlock-lake.vercel.app/tickets/TKT-AAAA-BBBB-CCCC");
    }

    @Test
    void withoutOneClearSiteAddressItHoldsJustTheReference() {
        assertThat(new TicketService(null, null, null, "https://*.vercel.app").qrContent("TKT-1")).isEqualTo("TKT-1");
        assertThat(new TicketService(null, null, null, "https://a.app,https://b.app").qrContent("TKT-1")).isEqualTo("TKT-1");
    }

    @Test
    void drawsASquareSvg() {
        String svg = TicketService.svg("TKT-AAAA-BBBB-CCCC");

        assertThat(svg).startsWith("<svg").contains("viewBox=\"0 0 ").endsWith("</svg>");
    }
}
