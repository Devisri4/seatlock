package com.devisri.seatlock.catalog;

import com.devisri.seatlock.FixedClock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** The catalog on the in-memory H2 database (no Docker needed). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(FixedClock.class)
class H2CatalogApiTest extends CatalogApiTest {
}
