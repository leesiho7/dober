package com.example.demo.repository;

import com.example.demo.model.entity.Trader;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TraderRepository extends JpaRepository<Trader, Long> {

    Optional<Trader> findByHandle(String handle);
}
