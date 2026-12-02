package com.example.demo.controller;

import com.example.demo.model.dto.ChallengeBoardResponse;
import com.example.demo.service.ChallengeBoardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/challenge")
@RequiredArgsConstructor
public class ChallengeController {

    private final ChallengeBoardService challengeBoardService;

    @GetMapping("/board/{userId}")
    public ChallengeBoardResponse getBoard(@PathVariable String userId) {
        return challengeBoardService.getBoard(userId);
    }
}
