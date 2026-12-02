package com.example.demo.controller;

import com.example.demo.model.dto.AccountResponse;
import com.example.demo.model.dto.ParticipationRequest;
import com.example.demo.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/participations")
@RequiredArgsConstructor
public class ParticipationController {

    private final AccountService accountService;

    @PostMapping
    public AccountResponse participate(
        @Valid @RequestBody ParticipationRequest request,
        @RequestHeader(value = "X-View-Token", required = false) String viewToken
    ) {
        return accountService.participate(request, viewToken);
    }
}
