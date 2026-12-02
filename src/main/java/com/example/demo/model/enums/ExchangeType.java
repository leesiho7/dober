package com.example.demo.model.enums;

/**
 * Supported exchanges for Season 1 (one exchange per trader per season).
 */
public enum ExchangeType {
    BINANCE(false),
    BYBIT(false),
    OKX(true);

    private final boolean passphraseRequired;

    ExchangeType(boolean passphraseRequired) {
        this.passphraseRequired = passphraseRequired;
    }

    public boolean isPassphraseRequired() {
        return passphraseRequired;
    }
}
