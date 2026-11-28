package com.devisri.seatlock.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One auditorium of a cinema. Its physical seats are rows in screen_seats. */
@Entity
@Table(name = "screens")
public class Screen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cinema_id", nullable = false)
    private Long cinemaId;

    @Column(nullable = false)
    private String name;

    protected Screen() {
        // for JPA
    }

    public Screen(long cinemaId, String name) {
        this.cinemaId = cinemaId;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Long getCinemaId() {
        return cinemaId;
    }

    public String getName() {
        return name;
    }
}
