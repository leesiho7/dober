package com.example.demo.repository;

import com.example.demo.model.entity.BalanceSnapshot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BalanceSnapshotRepository extends JpaRepository<BalanceSnapshot, Long> {

    List<BalanceSnapshot> findByAccountIdOrderByRecordedAtDesc(Long accountId, Pageable pageable);
}
