package com.example.demo.controller;

import com.example.demo.model.dto.AssetViewResponse;
import com.example.demo.service.AssetViewService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class AssetController {

    private final AssetViewService assetViewService;

    /** Owner-only: requires the private view token issued at signup in the X-View-Token header. */
    @GetMapping("/{userId}")
    public AssetViewResponse getAssets(
        @PathVariable String userId,
        @RequestHeader(value = "X-View-Token", required = false) String viewToken
    ) {
        return assetViewService.getAssets(userId, viewToken);
    }
}
