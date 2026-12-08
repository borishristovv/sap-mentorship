package dev.borishristov.heartbeat;

import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class StatisticsService {

    private final CheckHistoryRepository historyRepository;

    public StatisticsService(CheckHistoryRepository historyRepository) {
        this.historyRepository = historyRepository;
    }

    public Statistics getStatistics(String monitorId) {
        List<CheckHistory> history =
                historyRepository.findByMonitorIdOrderByCheckedAtDesc(monitorId);

        long total = history.size();

        long down = history.stream()
                .filter(h -> h.getStatus() == WebsiteStatus.DOWN)
                .count();

        long degraded = history.stream()
                .filter(h -> h.getStatus() == WebsiteStatus.DEGRADED)
                .count();

        double uptime = total == 0 ? 0 :
                100.0 * (total - down) / total;

        double averageResponseTime = history.stream()
                .filter(h -> h.getResponseTimeMs() != null)
                .mapToLong(CheckHistory::getResponseTimeMs)
                .average()
                .orElse(0);

        return new Statistics(total, down, degraded,
                uptime, averageResponseTime);
    }

    public record Statistics(
            long totalChecks,
            long failedChecks,
            long degradedChecks,
            double uptimePercentage,
            double averageResponseTimeMs
    ) {}
}
