package com.example.demo.controller;

import com.example.demo.model.dto.LeaderboardEntryResponse;
import com.example.demo.service.LeaderboardService;
import com.example.demo.service.SeasonService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/leaderboard")
@RequiredArgsConstructor
public class LeaderboardController {

    private final LeaderboardService leaderboardService;
    private final SeasonService seasonService;

    @GetMapping
    public List<LeaderboardEntryResponse> getLeaderboard(
        @RequestParam(required = false) Long seasonId,
        @RequestParam(defaultValue = "50") int limit
    ) {
        Long targetSeasonId = seasonId != null
            ? seasonId
            : seasonService.getActiveSeasonEntity().getId();
        return leaderboardService.getLeaderboard(targetSeasonId, limit);
    }
}
