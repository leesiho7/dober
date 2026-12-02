package com.example.demo.controller;

import com.example.demo.model.dto.CreateSeasonRequest;
import com.example.demo.model.dto.SeasonResponse;
import com.example.demo.service.SeasonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/seasons")
@RequiredArgsConstructor
public class SeasonController {

    private final SeasonService seasonService;

    @GetMapping
    public List<SeasonResponse> listSeasons() {
        return seasonService.listSeasons();
    }

    @GetMapping("/active")
    public SeasonResponse getActiveSeason() {
        return seasonService.getActiveSeason();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SeasonResponse createSeason(@Valid @RequestBody CreateSeasonRequest request) {
        return seasonService.createSeason(request);
    }
}
