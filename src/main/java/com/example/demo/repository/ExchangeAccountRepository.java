package com.example.demo.repository;

import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.enums.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExchangeAccountRepository extends JpaRepository<ExchangeAccount, Long> {

    boolean existsByTraderIdAndSeasonId(Long traderId, Long seasonId);

    boolean existsBySeasonIdAndApiKeyHash(Long seasonId, String apiKeyHash);

    @Query("""
        select ea from ExchangeAccount ea
        join fetch ea.trader
        join fetch ea.season
        where ea.id = :id
        """)
    Optional<ExchangeAccount> findDetailedById(@Param("id") Long id);

    @Query("""
        select ea from ExchangeAccount ea
        join fetch ea.trader
        join fetch ea.season
        where ea.trader.handle = :handle and ea.season.id = :seasonId
        """)
    Optional<ExchangeAccount> findByTraderHandleAndSeasonId(
        @Param("handle") String handle,
        @Param("seasonId") Long seasonId
    );

    @Query("""
        select ea from ExchangeAccount ea
        join fetch ea.trader
        join fetch ea.season
        where ea.season.id = :seasonId
          and ea.status <> :excludedStatus
        order by ea.roiPercent desc, ea.currentEquityUsdt desc, ea.id asc
        """)
    List<ExchangeAccount> findLeaderboardBySeasonId(
        @Param("seasonId") Long seasonId,
        @Param("excludedStatus") AccountStatus excludedStatus
    );

    @Query("""
        select ea from ExchangeAccount ea
        join fetch ea.trader
        join fetch ea.season
        where ea.season.active = true
          and ea.status <> :excludedStatus
        """)
    List<ExchangeAccount> findAllActiveSeasonSyncCandidates(@Param("excludedStatus") AccountStatus excludedStatus);
}
