package com.example.demo.service;

import com.example.demo.model.dto.CreateSeasonRequest;
import com.example.demo.model.dto.SeasonResponse;
import com.example.demo.model.entity.Season;
import com.example.demo.repository.SeasonRepository;
import com.example.demo.service.exception.BusinessRuleException;
import com.example.demo.service.exception.DuplicateResourceException;
import com.example.demo.service.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SeasonService {

    private final SeasonRepository seasonRepository;

    @Transactional(readOnly = true)
    public List<SeasonResponse> listSeasons() {
        return seasonRepository.findAll(Sort.by(Sort.Direction.DESC, "startsAt"))
            .stream()
            .map(SeasonResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public Season getActiveSeasonEntity() {
        return seasonRepository.findFirstByActiveTrueOrderByStartsAtDesc()
            .orElseThrow(() -> new ResourceNotFoundException("No active season found"));
    }

    @Transactional(readOnly = true)
    public Season getSeasonEntity(Long seasonId) {
        return seasonRepository.findById(seasonId)
            .orElseThrow(() -> new ResourceNotFoundException("Season not found: " + seasonId));
    }

    @Transactional(readOnly = true)
    public SeasonResponse getActiveSeason() {
        return SeasonResponse.from(getActiveSeasonEntity());
    }

    @Transactional
    public SeasonResponse createSeason(CreateSeasonRequest request) {
        String normalizedCode = request.code().trim();
        if (seasonRepository.existsByCode(normalizedCode)) {
            throw new DuplicateResourceException("Season code already exists: " + normalizedCode);
        }
        if (!request.endsAt().isAfter(request.startsAt())) {
            throw new BusinessRuleException("Season end time must be after start time");
        }
        Season season = new Season(
            normalizedCode,
            request.name().trim(),
            request.initialSeedUsdt(),
            request.startsAt(),
            request.endsAt(),
            request.active()
        );
        return SeasonResponse.from(seasonRepository.save(season));
    }
}
