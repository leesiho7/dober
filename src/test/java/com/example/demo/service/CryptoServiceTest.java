package com.example.demo.service;

import com.example.demo.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoServiceTest {

    private final CryptoService cryptoService = new CryptoService(propertiesWithKey("test-only-aes-secret-key-0123456789abcdef"));

    private static AppProperties propertiesWithKey(String key) {
        AppProperties properties = new AppProperties();
        properties.getCrypto().setSecretKey(key);
        return properties;
    }

    @Test
    void missingOrShortSecretKeyFailsFast() {
        assertThatThrownBy(() -> new CryptoService(new AppProperties()))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("AES_SECRET_KEY");
        assertThatThrownBy(() -> new CryptoService(propertiesWithKey("  ")))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("AES_SECRET_KEY");
        assertThatThrownBy(() -> new CryptoService(propertiesWithKey("too-short")))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("at least 32");
    }

    @Test
    void encryptAndDecryptRoundTripWithUniqueCiphertexts() {
        String rawSecret = "my-exchange-secret-12345";
        String enc1 = cryptoService.encrypt(rawSecret);
        String enc2 = cryptoService.encrypt(rawSecret);

        assertThat(enc1).isNotEqualTo(enc2);
        assertThat(cryptoService.decrypt(enc1)).isEqualTo(rawSecret);
        assertThat(cryptoService.decrypt(enc2)).isEqualTo(rawSecret);
    }

    @Test
    void maskKeyProtectsMiddleCharacters() {
        assertThat(cryptoService.maskKey("abcd12345678wxyz")).isEqualTo("abcd****wxyz");
        assertThat(cryptoService.maskKey("short")).isEqualTo("****");
    }

    @Test
    void hmacHelpersProduceDeterministicSignatures() {
        String hex = cryptoService.hmacSha256Hex("secret", "timestamp=1000&recvWindow=5000");
        String b64 = cryptoService.hmacSha256Base64("secret", "2026-12-01T00:00:00.000ZGET/api/v5/account/balance");

        assertThat(hex).hasSize(64);
        assertThat(b64).isNotBlank();
    }
}
