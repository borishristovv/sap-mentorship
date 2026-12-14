
package dev.borishristov.heartbeat;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDate;
import java.util.Locale;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import java.io.PrintStream;
import java.net.URI;
import java.util.List;

/**
 * Entry point for Heartbeat.
 * Provides CLI commands for managing monitors and checking websites.
 * Supports continuous monitoring when enabled through configuration.
 */
@SpringBootApplication
public class HeartbeatApplication {

    public static void main(String[] args) {
        SpringApplication.run(HeartbeatApplication.class, args);
    }

    @Bean(destroyMethod = "")
    PrintStream outputStream() {
        return System.out;
    }

    @Bean
    CommandLineRunner runChecker(WebsiteChecker checker,
                                 MonitorRepository repository,
                                 StatisticsService statisticsService,
                                 PrintStream out,
                                 @Value("${heartbeat.monitor.enabled:false}") boolean monitoringEnabled) {

        return args -> {
            if (monitoringEnabled) {
                return;
            }

            if (args.length == 1 && args[0].equals("list")) {
                listMonitors(repository, out);
            } else if (args.length == 2 && args[0].equals("remove")) {
                removeMonitor(args[1], repository, out);
            } else if (args.length == 2 && args[0].equals("add")) {
                addMonitor(args[1], repository, out);
            } else if (args.length == 2 && args[0].equals("stats")) {
                showStatistics(args[1], repository, statisticsService, out);
            } else if (args.length == 1) {
                checkWebsite(args[0], checker, out);
            } else {
                printUsage(out);
            }
        };
    }

    private void showStatistics(
            String monitorId,
            MonitorRepository repository,
            StatisticsService statisticsService,
            PrintStream out
    ) {
        Monitor monitor = repository.findById(monitorId).orElse(null);

        if (monitor == null) {
            out.println("Monitor not found: " + monitorId);
            return;
        }

        StatisticsService.Statistics stats =
                statisticsService.getStatistics(monitorId);

        if (stats.totalChecks() == 0) {
            out.println("No historical checks for " + monitor.getUrl());
            return;
        }

        out.println("Website: " + monitor.getUrl());
        out.println("Total checks: " + stats.totalChecks());
        out.println("Failed checks: " + stats.failedChecks());
        out.println("Degraded checks: " + stats.degradedChecks());

        out.printf(Locale.US,
                "Uptime: %.2f%%%n", stats.uptimePercentage());

        out.printf(Locale.US,
                "Average response time: %.2f ms%n",
                stats.averageResponseTimeMs());
    }


    private void listMonitors(MonitorRepository repository, PrintStream out) {
        List<Monitor> monitors = repository.findAll();

        if (monitors.isEmpty()) {
            out.println("No monitored websites found.");
            return;
        }

        for (Monitor monitor : monitors) {
            out.println("ID: " + monitor.getId());
            out.println("URL: " + monitor.getUrl());
            out.println();
        }
    }

    private void removeMonitor(String id, MonitorRepository repository, PrintStream out) {
        if (!repository.existsById(id)) {
            out.println("Monitor not found: " + id);
            return;
        }

        repository.deleteById(id);

        out.println("Monitor removed successfully!");
        out.println("ID: " + id);
    }

    private void addMonitor(String url, MonitorRepository repository, PrintStream out) {
        if (!isValidUrl(url)) {
            out.println("Invalid website URL.");
            return;
        }

        Monitor monitor = new Monitor(url);
        Monitor saved = repository.save(monitor);

        out.println("Website added successfully!");
        out.println("ID: " + saved.getId());
        out.println("URL: " + saved.getUrl());
    }

    private boolean isValidUrl(String url) {
        try {
            URI uri = URI.create(url);

            return ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;

        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void checkWebsite(String url, WebsiteChecker checker, PrintStream out) {
        CheckResult result = checker.check(url);

        out.println("Website: " + result.url());
        out.println("Status: " + result.status());

        if (result.error() != null) {
            out.println("Error: " + result.error());
        } else {
            out.println("HTTP Status: " + result.httpStatus());
            out.println("Response Time: " + result.responseTimeMs() + " ms");
        }

        if (result.tlsExpiry() != null) {
            long daysRemaining = ChronoUnit.DAYS.between(
                    Instant.now().atZone(ZoneOffset.UTC).toLocalDate(),
                    result.tlsExpiry().atZone(ZoneOffset.UTC).toLocalDate()
            );

            out.println("TLS Certificate Expires: " + result.tlsExpiry());
            out.println("Days Remaining: " + daysRemaining);

            out.println("TLS Status: " + TlsCertificateChecker.getExpiryStatus(
                    result.tlsExpiry(),
                    LocalDate.now(ZoneOffset.UTC)
            ));
        } else {
            out.println("TLS Expiry: Unavailable or not applicable");
        }
    }

    private void printUsage(PrintStream out) {
        out.println("Usage:");
        out.println("  heartbeat <url>");
        out.println("  heartbeat add <url>");
        out.println("  heartbeat list");
        out.println("  heartbeat remove <id>");
        out.println("  heartbeat stats <monitor-id>");
    }
}
