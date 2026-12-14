package dev.borishristov.heartbeat;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "check_results")
public class CheckHistory {

    @Id
    private String id;

    private String monitorId;
    private String url;
    private Instant checkedAt;
    private WebsiteStatus status;
    private Integer httpStatus;
    private Long responseTimeMs;
    private String error;
    private Instant tlsExpiry;

    protected CheckHistory() {
    }

    public CheckHistory(
            String monitorId,
            CheckResult result,
            Instant checkedAt
    ) {
        this.monitorId = monitorId;
        this.url = result.url();
        this.checkedAt = checkedAt;
        this.status = result.status();
        this.httpStatus = result.httpStatus();
        this.responseTimeMs = result.responseTimeMs();
        this.error = result.error();
        this.tlsExpiry = result.tlsExpiry();
    }

    public String getId() {
        return id;
    }

    public String getMonitorId() {
        return monitorId;
    }

    public String getUrl() {
        return url;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public WebsiteStatus getStatus() {
        return status;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public Long getResponseTimeMs() {
        return responseTimeMs;
    }

    public String getError() {
        return error;
    }

    public Instant getTlsExpiry() {
        return tlsExpiry;
    }
}
