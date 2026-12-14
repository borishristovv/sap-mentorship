package dev.borishristov.heartbeat;

import org.springframework.stereotype.Component;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Component
public class TlsCertificateChecker {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    public Instant getExpiryDate(String url) throws IOException {
        URI uri = URI.create(url);

        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new IllegalArgumentException("Expected a valid HTTPS URL");
        }

        String host = uri.getHost();
        int port = uri.getPort() == -1 ? 443 : uri.getPort();

        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();

        try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
            int timeoutMillis = Math.toIntExact(TIMEOUT.toMillis());
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);

            SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);

            socket.startHandshake();

            X509Certificate certificate = (X509Certificate) socket.getSession().getPeerCertificates()[0];

            return certificate.getNotAfter().toInstant();
        }
    }

    /**
     * Returns the certificate's expiry status based on days remaining.
     *
     * @param expiry certificate expiration timestamp
     * @param today current date in UTC
     * @return VALID, EXPIRING SOON, or EXPIRED
     */
    public static String getExpiryStatus(Instant expiry, LocalDate today) {
        long daysRemaining = ChronoUnit.DAYS.between(
                today,
                expiry.atZone(ZoneOffset.UTC).toLocalDate()
        );

        if (daysRemaining < 0) {
            return "EXPIRED";
        }

        if (daysRemaining < 30) {
            return "EXPIRING SOON";
        }

        return "VALID";
    }
}
