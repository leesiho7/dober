package com.example.demo.service;

import com.example.demo.model.dto.AssetViewResponse;
import com.example.demo.model.dto.AssetViewResponse.Holding;
import com.example.demo.model.dto.AssetViewResponse.Position;
import com.example.demo.model.entity.ExchangeAccount;
import com.example.demo.model.entity.Trader;
import com.example.demo.repository.ExchangeAccountRepository;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.ForbiddenException;
import com.example.demo.service.exception.ResourceNotFoundException;
import com.example.demo.service.exchange.ExchangeClient;
import com.example.demo.service.exchange.ExchangeClient.AssetHolding;
import com.example.demo.service.exchange.ExchangeClient.AssetOverview;
import com.example.demo.service.exchange.ExchangeClient.ExchangeCredentials;
import com.example.demo.service.exchange.ExchangeClientRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Live asset view for the account owner. Access requires the private view token issued at signup (no password
 * prompt); the exchange data is fetched on demand with the stored read-only key and is not stored.
 */
@Service
@RequiredArgsConstructor
public class AssetViewService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TraderRepository traderRepository;
    private final ExchangeAccountRepository exchangeAccountRepository;
    private final SeasonService seasonService;
    private final CryptoService cryptoService;
    private final ExchangeClientRegistry exchangeClientRegistry;

    @Transactional(readOnly = true)
    public AssetViewResponse getAssets(String userId, String viewToken) {
        String handle = userId.trim().toLowerCase(Locale.ROOT);
        Trader trader = traderRepository.findByHandle(handle)
            .orElseThrow(() -> new ResourceNotFoundException("User not found: " + handle));
        if (!trader.matchesViewToken(viewToken)) {
            throw new ForbiddenException("자산 현황은 가입한 본인의 브라우저에서만 볼 수 있습니다.");
        }
        ExchangeAccount account = exchangeAccountRepository
            .findByTraderHandleAndSeasonId(handle, seasonService.getActiveSeasonEntity().getId())
            .orElseThrow(() -> new ResourceNotFoundException("연동된 거래소 계정이 없습니다."));

        ExchangeCredentials credentials = new ExchangeCredentials(
            cryptoService.decrypt(account.getEncryptedApiKey()),
            cryptoService.decrypt(account.getEncryptedApiSecret()),
            cryptoService.decrypt(account.getEncryptedApiPassphrase())
        );
        ExchangeClient client = exchangeClientRegistry.getClient(account.getExchange());
        return toResponse(handle, account.getExchange().name(), client.fetchAssetOverview(credentials));
    }

    static AssetViewResponse toResponse(String userId, String exchange, AssetOverview overview) {
        BigDecimal holdingsTotal = overview.holdings().stream()
            .map(AssetHolding::usdValue)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Holding> holdings = overview.holdings().stream()
            .map(h -> new Holding(h.symbol(), h.amount(), h.usdValue(),
                holdingsTotal.signum() <= 0
                    ? BigDecimal.ZERO
                    : h.usdValue().multiply(HUNDRED).divide(holdingsTotal, 2, RoundingMode.HALF_UP)))
            .toList();
        List<Position> positions = overview.positions().stream()
            .map(p -> new Position(p.symbol(), p.side(), p.leverage(), p.size(), p.entryPrice(),
                p.markPrice(), p.liquidationPrice(), p.unrealizedPnl()))
            .toList();
        return new AssetViewResponse(userId, exchange, Instant.now(), overview.totalUsd(), holdings, positions);
    }
}
