package dev.borishristov.heartbeat;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StatisticsServiceTest {

    @Test
    void shouldCalculateStatisticsCorrectly() {
        CheckHistoryRepository repository =
                mock(CheckHistoryRepository.class);

        String monitorId = "test-monitor";

        List<CheckHistory> history = List.of(
                createHistory(monitorId, WebsiteStatus.UP, 100L),
                createHistory(monitorId, WebsiteStatus.UP, 200L),
                createHistory(monitorId, WebsiteStatus.DOWN, null),
                createHistory(monitorId, WebsiteStatus.DEGRADED, 1200L),
                createHistory(monitorId, WebsiteStatus.UP, 300L)
        );

        when(repository.findByMonitorIdOrderByCheckedAtDesc(monitorId)).thenReturn(history);

        StatisticsService service = new StatisticsService(repository);

        StatisticsService.Statistics stats = service.getStatistics(monitorId);

        assertEquals(5, stats.totalChecks());
        assertEquals(1, stats.failedChecks());
        assertEquals(1, stats.degradedChecks());
        assertEquals(80.0, stats.uptimePercentage(), 0.001);
        assertEquals(450.0, stats.averageResponseTimeMs(), 0.001);
    }

    private CheckHistory createHistory(
            String monitorId,
            WebsiteStatus status,
            Long responseTime
    ) {
        CheckResult result = new CheckResult(
                "https://example.com",
                responseTime == null ? null : 200,
                responseTime,
                status,
                null,
                null
        );

        return new CheckHistory(monitorId, result, Instant.now());
    }
}
