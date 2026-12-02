package com.example.demo.controller;

import com.example.demo.model.dto.AccountResponse;
import com.example.demo.model.dto.RegisterAccountRequest;
import com.example.demo.model.dto.SnapshotResponse;
import com.example.demo.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse registerAccount(@Valid @RequestBody RegisterAccountRequest request) {
        return accountService.registerAccount(request);
    }

    @GetMapping("/{accountId}")
    public AccountResponse getAccount(@PathVariable Long accountId) {
        return accountService.getAccount(accountId);
    }

    @GetMapping("/by-trader/{traderHandle}")
    public AccountResponse getAccountByTrader(
        @PathVariable String traderHandle,
        @RequestParam(required = false) Long seasonId
    ) {
        return accountService.getAccountByTrader(traderHandle, seasonId);
    }

    @PostMapping("/{accountId}/sync")
    public AccountResponse syncAccount(@PathVariable Long accountId) {
        return accountService.syncAccount(accountId);
    }

    @GetMapping("/{accountId}/snapshots")
    public List<SnapshotResponse> getSnapshots(
        @PathVariable Long accountId,
        @RequestParam(defaultValue = "50") int limit
    ) {
        return accountService.getSnapshots(accountId, limit);
    }
}
