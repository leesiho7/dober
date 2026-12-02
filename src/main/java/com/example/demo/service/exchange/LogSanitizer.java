package com.example.demo.service.exchange;

/** Keeps request URLs and signatures out of logs and stored status notes. */
public final class LogSanitizer {

    private LogSanitizer() {
    }

    public static String mask(String message) {
        if (message == null) {
            return "";
        }
        return message
            .replaceAll("(?i)(signature|api[_-]?key|secret|passphrase)=[^&\\s\"]+", "$1=***")
            .replaceAll("https?://[^\\s\"]+", "<url>");
    }
}
