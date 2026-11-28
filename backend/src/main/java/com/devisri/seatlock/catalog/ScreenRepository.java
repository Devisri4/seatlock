package com.devisri.seatlock.catalog;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ScreenRepository extends JpaRepository<Screen, Long> {

    List<Screen> findByCinemaIdOrderByNameAsc(Long cinemaId);
}
