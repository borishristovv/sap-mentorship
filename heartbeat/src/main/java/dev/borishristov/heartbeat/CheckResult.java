package dev.borishristov.heartbeat;

import java.time.Instant;

/**
 * Represents the outcome of a single website check.
 *
 * @param url the checked website URL
 * @param httpStatus the HTTP response code, or null if unavailable
 * @param responseTimeMs the elapsed response time, or null if unavailable
 * @param status the classified website health status
 * @param error the error description, or null if the request succeeded
 * @param tlsExpiry the TLS certificate expiration timestamp, or null if unavailable or not applicable
 */
public record CheckResult(
        String url,
        Integer httpStatus,
        Long responseTimeMs,
        WebsiteStatus status,
        String error,
        Instant tlsExpiry
) {
}
