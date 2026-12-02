package com.example.demo.repository;

import com.example.demo.model.entity.Season;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Long> {

    Optional<Season> findFirstByActiveTrueOrderByStartsAtDesc();

    boolean existsByCode(String code);
}
