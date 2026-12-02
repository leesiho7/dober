package com.example.demo.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 1불 챌린지 391-cell quest board of one user. Completed cells always form a prefix (1..completedCount).
 */
public record ChallengeBoardResponse(
    String userId,
    String nickname,
    int totalCells,
    int completedCount,
    double completionRate,
    BigDecimal minTakeProfitUsd,
    List<CompletedCell> completedCells
) {
    public record CompletedCell(int cell, String title, Instant completedAt) {
    }
}
