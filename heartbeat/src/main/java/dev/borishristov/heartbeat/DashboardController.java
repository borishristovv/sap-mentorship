package dev.borishristov.heartbeat;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Controller
public class DashboardController {

    private final MonitorRepository monitorRepository;
    private final CheckHistoryRepository historyRepository;
    private final StatisticsService statisticsService;

    public DashboardController(
            MonitorRepository monitorRepository,
            CheckHistoryRepository historyRepository,
            StatisticsService statisticsService
    ) {
        this.monitorRepository = monitorRepository;
        this.historyRepository = historyRepository;
        this.statisticsService = statisticsService;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        List<MonitorRow> rows = new ArrayList<>();

        for (Monitor monitor : monitorRepository.findAll()) {
            List<CheckHistory> history =
                    historyRepository.findByMonitorIdOrderByCheckedAtDesc(
                            monitor.getId()
                    );

            StatisticsService.Statistics stats =
                    statisticsService.getStatistics(monitor.getId());

            String status = "NO DATA";
            String tlsStatus = "N/A";
            String tlsExpiry = "N/A";

            if (!history.isEmpty()) {
                CheckHistory latest = history.get(0);
                status = latest.getStatus().name();

                Instant expiry = latest.getTlsExpiry();

                if (expiry != null) {
                    LocalDate today = LocalDate.now(ZoneOffset.UTC);

                    long days = ChronoUnit.DAYS.between(
                            today,
                            expiry.atZone(ZoneOffset.UTC).toLocalDate()
                    );

                    tlsExpiry = days + " days";
                    tlsStatus = TlsCertificateChecker.getExpiryStatus(
                            expiry, today
                    );
                }
            }

            rows.add(new MonitorRow(
                    monitor.getId(),
                    monitor.getUrl(),
                    status,
                    stats.uptimePercentage(),
                    stats.averageResponseTimeMs(),
                    tlsExpiry,
                    tlsStatus
            ));
        }

        model.addAttribute("monitors", rows);
        return "dashboard";
    }

    @PostMapping("/add")
    public String addMonitor(@RequestParam String url) {
        try {
            URI uri = URI.create(url);

            if (uri.getHost() == null ||
                    (!"http".equalsIgnoreCase(uri.getScheme())
                            && !"https".equalsIgnoreCase(uri.getScheme()))) {
                return "redirect:/?error=invalid";
            }

            monitorRepository.save(new Monitor(url));
            return "redirect:/";

        } catch (IllegalArgumentException e) {
            return "redirect:/?error=invalid";
        }
    }

    @PostMapping("/remove")
    public String removeMonitor(@RequestParam String id) {
        monitorRepository.deleteById(id);
        return "redirect:/";
    }

    public record MonitorRow(
            String id,
            String url,
            String status,
            double uptime,
            double averageResponseTime,
            String tlsExpiry,
            String tlsStatus
    ) {}
}
