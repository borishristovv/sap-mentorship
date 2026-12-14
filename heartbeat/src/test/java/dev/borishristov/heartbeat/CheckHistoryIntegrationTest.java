package dev.borishristov.heartbeat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.mongodb.MongoDBContainer;

import java.io.OutputStream;
import java.io.PrintStream;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.time.Instant;

@SpringBootTest
@Import(CheckHistoryIntegrationTest.MongoTestConfig.class)
class CheckHistoryIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class MongoTestConfig {

        @Bean
        @ServiceConnection
        MongoDBContainer mongoDBContainer() {
            return new MongoDBContainer("mongo:8.0");
        }
    }

    @Autowired
    private MonitorRepository monitorRepository;

    @Autowired
    private CheckHistoryRepository historyRepository;

    @Test
    void shouldSaveWebsiteCheckHistory() {
        String url = "https://example.com";

        Instant expiry = Instant.parse("2027-06-01T00:00:00Z");
        Monitor monitor = monitorRepository.save(new Monitor(url));

        WebsiteChecker checker = mock(WebsiteChecker.class);
        when(checker.check(url)).thenReturn(
                new CheckResult(url, 200, 150L, WebsiteStatus.UP, null, expiry)
        );

        try (PrintStream out = new PrintStream(OutputStream.nullOutputStream())) {

            WebsiteMonitor websiteMonitor = new WebsiteMonitor(
                    checker,
                    monitorRepository,
                    historyRepository,
                    out,
                    Duration.ofSeconds(60),
                    Duration.ZERO
            );

            try {
                websiteMonitor.checkWebsites();

                List<CheckHistory> history =
                        historyRepository.findByMonitorIdOrderByCheckedAtDesc(
                                monitor.getId()
                        );

                assertEquals(1, history.size());

                CheckHistory saved = history.get(0);

                assertEquals(monitor.getId(), saved.getMonitorId());
                assertEquals(url, saved.getUrl());
                assertEquals(WebsiteStatus.UP, saved.getStatus());
                assertEquals(200, saved.getHttpStatus());
                assertEquals(150L, saved.getResponseTimeMs());
                assertNotNull(saved.getCheckedAt());
                assertEquals(expiry, saved.getTlsExpiry());

            } finally {
                websiteMonitor.stopMonitoring();
                historyRepository.deleteAll(
                        historyRepository.findByMonitorIdOrderByCheckedAtDesc(
                                monitor.getId()
                        )
                );
                monitorRepository.deleteById(monitor.getId());
            }
        }
    }
}