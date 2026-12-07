package com.nr.ams.controller;

import com.nr.ams.dto.AirportResponse;
import com.nr.ams.service.AirportInfoService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public airport search. */
@RestController
@RequestMapping("/airports")
public class AirportController {

    private final AirportInfoService service;

    public AirportController(AirportInfoService service) {
        this.service = service;
    }

    /** GET /airports?city=&state=&country= */
    @GetMapping
    public List<AirportResponse> search(@RequestParam(required = false) String city,
                                        @RequestParam(required = false) String state,
                                        @RequestParam(required = false) String country) {
        return service.search(city, state, country);
    }
}
