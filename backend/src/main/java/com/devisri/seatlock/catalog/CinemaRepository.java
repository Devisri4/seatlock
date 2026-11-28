package com.devisri.seatlock.catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CinemaRepository extends JpaRepository<Cinema, Long> {

    List<Cinema> findAllByOrderByNameAsc();
}
