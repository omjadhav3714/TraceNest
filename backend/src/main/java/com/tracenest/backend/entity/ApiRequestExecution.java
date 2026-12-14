package com.tracenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
    name = "api_request_executions",
    indexes = {
        @Index(
            name = "idx_execution_request_time",
            columnList = "saved_request_id, executed_at"
        )
    }
)
public class ApiRequestExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "saved_request_id", nullable = false)
    private ApiSavedRequest savedRequest;

    @Column(nullable = false, length = 10)
    private String requestMethod;

    @Column(nullable = false, length = 2048)
    private String requestUrl;

    @Column(length = 30)
    private String executionStatus;

    private Integer statusCode;

    private Long responseTimeMs;

    @Column(columnDefinition = "TEXT")
    private String responseBody;

    @Column(columnDefinition = "TEXT")
    private String responseHeadersJson;

    @Column(length = 2000)
    private String errorMessage;

    @Column(nullable = false)
    private LocalDateTime executedAt;

    @Column(nullable = false)
private boolean responseBodyTruncated;

    @PrePersist
    protected void onCreate() {
        executedAt = LocalDateTime.now();
    }

    @Column
private UUID environmentId;

@Column(length = 100)
private String environmentName;

public UUID getEnvironmentId() {
    return environmentId;
}

public void setEnvironmentId(UUID environmentId) {
    this.environmentId = environmentId;
}

public String getEnvironmentName() {
    return environmentName;
}

public void setEnvironmentName(String environmentName) {
    this.environmentName = environmentName;
}
    public UUID getId() {
        return id;
    }

    public ApiSavedRequest getSavedRequest() {
        return savedRequest;
    }

    public void setSavedRequest(ApiSavedRequest savedRequest) {
        this.savedRequest = savedRequest;
    }

    public String getRequestMethod() {
        return requestMethod;
    }

    public void setRequestMethod(String requestMethod) {
        this.requestMethod = requestMethod;
    }

    public String getRequestUrl() {
        return requestUrl;
    }

    public void setRequestUrl(String requestUrl) {
        this.requestUrl = requestUrl;
    }

    public String getExecutionStatus() {
        return executionStatus;
    }
    public boolean isResponseBodyTruncated() {
    return responseBodyTruncated;
}

public void setResponseBodyTruncated(boolean responseBodyTruncated) {
    this.responseBodyTruncated = responseBodyTruncated;
}

    public void setExecutionStatus(String executionStatus) {
        this.executionStatus = executionStatus;
    }

    public Integer getStatusCode() {
        return statusCode;
    }

    public void setStatusCode(Integer statusCode) {
        this.statusCode = statusCode;
    }

    public Long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public void setResponseBody(String responseBody) {
        this.responseBody = responseBody;
    }

    public String getResponseHeadersJson() {
        return responseHeadersJson;
    }

    public void setResponseHeadersJson(String responseHeadersJson) {
        this.responseHeadersJson = responseHeadersJson;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getExecutedAt() {
        return executedAt;
    }
}