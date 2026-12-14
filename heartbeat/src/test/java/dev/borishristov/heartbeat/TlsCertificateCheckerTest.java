package dev.borishristov.heartbeat;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TlsCertificateCheckerTest {

    private final TlsCertificateChecker checker = new TlsCertificateChecker();

    @Test
    void shouldRejectHttpUrls() {
        assertThrows(
                IllegalArgumentException.class,
                () -> checker.getExpiryDate("http://example.com")
        );
    }

    @Test
    void shouldRejectUrlsWithoutHost() {
        assertThrows(
                IllegalArgumentException.class,
                () -> checker.getExpiryDate("https:///")
        );
    }

    @Test
    void shouldWarnWhenCertificateExpiresIn27Days() {
        LocalDate today = LocalDate.of(2026, 12, 14);

        Instant expiry = today.plusDays(27)
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant();

        String status = TlsCertificateChecker.getExpiryStatus(expiry, today);

        assertEquals("EXPIRING SOON", status);
    }
}
