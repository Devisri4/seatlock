package com.devisri.seatlock.catalog;

import java.util.List;

import com.devisri.seatlock.catalog.CatalogDtos.CinemaView;
import com.devisri.seatlock.catalog.CatalogDtos.MovieDetail;
import com.devisri.seatlock.catalog.CatalogDtos.MovieSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogController {

    private final CatalogService service;

    public CatalogController(CatalogService service) {
        this.service = service;
    }

    /** Films, newest first; the page splits them into "Now showing" and "Coming soon" by status. */
    @GetMapping("/api/movies")
    public List<MovieSummary> movies(@RequestParam(required = false) String q,
                                     @RequestParam(required = false) String genre,
                                     @RequestParam(required = false) String language) {
        return service.movies(q, genre, language);
    }

    @GetMapping("/api/movies/{slug}")
    public MovieDetail movie(@PathVariable String slug) {
        return service.movie(slug);
    }

    @GetMapping("/api/cinemas")
    public List<CinemaView> cinemas() {
        return service.cinemas();
    }
}
