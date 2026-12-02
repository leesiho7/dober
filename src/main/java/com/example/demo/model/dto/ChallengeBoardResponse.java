package com.example.demo.model.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 1불 챌린지 391-cell board of one user. Every cell is a profit target in USD; cells are cleared in order,
 * so completed cells always form a prefix (1..completedCount). Targets depend on the account's seed tier.
 */
public record ChallengeBoardResponse(
    String userId,
    String nickname,
    int totalCells,
    int completedCount,
    double completionRate,
    /** Seed-tier floor applied to every cell target; null when the user has not linked an account yet. */
    BigDecimal tierFloorUsd,
    /** Target (USD) of every cell, index 0 = cell 1. Uses the $1 tier when there is no account yet. */
    List<BigDecimal> targets,
    BigDecimal totalTargetUsd,
    BigDecimal clearedTargetUsd,
    List<CompletedCell> completedCells
) {
    public record CompletedCell(int cell, String title, BigDecimal targetUsd, Instant completedAt) {
    }
}
