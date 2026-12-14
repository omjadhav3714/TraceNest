
package com.tracenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
    name = "monitoring_results",
    indexes = {
        @Index(name = "idx_monitor_checked_at",
               columnList = "monitor_id, checked_at")
    }
)
public class MonitoringResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "monitor_id", nullable = false)
    private ApiMonitor monitor;

    @Column(nullable = false, length = 20)
    private String status;

    private Integer httpStatusCode;

    private Long responseTimeMs;

    @Column(length = 1000)
    private String errorMessage;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;

    public MonitoringResult() {
    }

    @PrePersist
    protected void onCreate() {
        checkedAt = LocalDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public ApiMonitor getMonitor() {
        return monitor;
    }

    public void setMonitor(ApiMonitor monitor) {
        this.monitor = monitor;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getHttpStatusCode() {
        return httpStatusCode;
    }

    public void setHttpStatusCode(Integer httpStatusCode) {
        this.httpStatusCode = httpStatusCode;
    }

    public Long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getCheckedAt() {
        return checkedAt;
    }
}
