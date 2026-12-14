package dev.borishristov.heartbeat;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.dao.DataAccessException;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import java.io.PrintStream;
import java.time.Duration;
import java.util.List;
import java.time.Instant;

/**
 * Periodically monitors websites using a dedicated scheduling thread.
 * Retrieves monitors from MongoDB and checks websites concurrently
 * using a fixed thread pool.
 */
@Component
@ConditionalOnProperty(
        name = "heartbeat.monitor.enabled",
        havingValue = "true"
)
public class WebsiteMonitor {

    private final WebsiteChecker checker;
    private final MonitorRepository repository;
    private final PrintStream out;
    private final Duration interval;
    private final Duration initialDelay;
    private final CheckHistoryRepository historyRepository;

    private volatile boolean running = false; // Ensures changes to running are visible across threads
    private Thread worker;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);

    public WebsiteMonitor(
            WebsiteChecker checker,
            MonitorRepository repository,
            CheckHistoryRepository historyRepository,
            PrintStream out,
            @Value("${heartbeat.monitor.interval}") Duration interval,
            @Value("${heartbeat.monitor.initial-delay:0s}") Duration initialDelay
    ) {
        this.checker = checker;
        this.repository = repository;
        this.out = out;
        this.interval = interval;
        this.initialDelay = initialDelay;
        this.historyRepository = historyRepository;
    }

    /**
     * Starts the monitoring thread after Spring Boot is ready.
     * Prevents multiple monitoring loops from starting on the same instance.
     */
    @EventListener(ApplicationReadyEvent.class)
    public synchronized void startMonitoring() {
        if (running) {
            return;
        }

        if (interval.isZero() || interval.isNegative()
                || initialDelay.isNegative()) {
            throw new IllegalArgumentException(
                    "Invalid monitoring interval or initial delay"
            );
        }

        running = true;

        worker = new Thread(this::monitorLoop, "heartbeat-monitor");
        worker.start();
    }

    private void monitorLoop() {
        try {
            Thread.sleep(initialDelay);

            while (running && !Thread.currentThread().isInterrupted()) {
                checkWebsites();

                if (running) {
                    Thread.sleep(interval);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            running = false;
        }
    }

    private record PendingCheck(
            String monitorId,
            Future<CheckResult> future
    ) {}


    /**
     * Retrieves monitored websites from MongoDB and checks them concurrently.
     * Saves each completed check to MongoDB and prints its result.
     */
    public void checkWebsites() {
        List<PendingCheck> pendingChecks = new ArrayList<>();

        for (Monitor monitor : repository.findAll()) {
            if (Thread.currentThread().isInterrupted()) {
                break;
            }

            Future<CheckResult> future = executor.submit(
                    () -> checker.check(monitor.getUrl())
            );

            pendingChecks.add(new PendingCheck(monitor.getId(), future));
        }

        for (PendingCheck pending : pendingChecks) {
            try {
                CheckResult result = pending.future().get();

                // Save the historical check result to MongoDB
                CheckHistory history = new CheckHistory(
                        pending.monitorId(),
                        result,
                        Instant.now()
                );

                try {
                    historyRepository.save(history);
                } catch (DataAccessException e) {
                    out.println("Failed to save check history for "
                            + result.url() + ": " + e.getMessage());
                }

                // Print the check result
                out.println("Website: " + result.url());
                out.println("Status: " + result.status());

                if (result.error() != null) {
                    out.println("Error: " + result.error());
                } else {
                    out.println("HTTP Status: " + result.httpStatus());
                    out.println("Response Time: "
                            + result.responseTimeMs() + " ms");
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

                out.println();

            } catch (InterruptedException e) {
                for (PendingCheck check : pendingChecks) {
                    check.future().cancel(true);
                }

                Thread.currentThread().interrupt();
                return;

            } catch (ExecutionException e) {
                out.println("Website check failed: " + e.getCause());
            }
        }
    }



    /**
     * Stops periodic monitoring during application shutdown.
     * Interrupts the monitoring thread, cancels executor tasks,
     * and waits for termination.
     */
    @PreDestroy
    public synchronized void stopMonitoring() {
        running = false;

        if (worker != null) {
            worker.interrupt();
        }

        executor.shutdownNow();

        try {
            if (worker != null) {
                worker.join(Duration.ofSeconds(5).toMillis()); // Wait up to 5 seconds for the monitoring thread to terminate
            }

            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                out.println("Warning: Executor did not terminate within 5 seconds.");
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
