package com.example.demo.config;

import com.example.demo.model.entity.Season;
import com.example.demo.repository.SeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

/**
 * Seeds December Season 1 ($50 fixed seed) when the database starts empty.
 */
@Component
@RequiredArgsConstructor
public class SeasonDataInitializer implements CommandLineRunner {

    private final SeasonRepository seasonRepository;
    private final AppProperties appProperties;

    @Override
    public void run(String... args) {
        if (seasonRepository.count() > 0) {
            return;
        }
        YearMonth december2026 = YearMonth.of(2026, 12);
        Instant startsAt = december2026.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant endsAt = december2026.atEndOfMonth().atTime(23, 59, 59).toInstant(ZoneOffset.UTC);

        Season season1 = new Season(
            "2026-12-S1",
            appProperties.getSeason().getDefaultName(),
            appProperties.getSeason().getDefaultSeedUsdt(),
            startsAt,
            endsAt,
            true
        );
        seasonRepository.save(season1);
    }
}
