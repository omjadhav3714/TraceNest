
package com.tracenest.backend.service;

import com.tracenest.backend.entity.ApiMonitor;
import com.tracenest.backend.entity.MonitoringResult;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiMonitorRepository;
import com.tracenest.backend.repository.MonitoringResultRepository;
import com.tracenest.backend.security.UrlSafetyValidator;

import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.util.Timeout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class MonitoringEngineService {

    private static final Logger log =
            LoggerFactory.getLogger(MonitoringEngineService.class);

    private final ApiMonitorRepository monitorRepository;
    private final MonitoringResultRepository resultRepository;
    private final UrlSafetyValidator urlSafetyValidator;
    private final IncidentService incidentService;
    private final CloseableHttpClient httpClient;

    public MonitoringEngineService(
            ApiMonitorRepository monitorRepository,
            MonitoringResultRepository resultRepository,
            UrlSafetyValidator urlSafetyValidator,
            IncidentService incidentService,
            CloseableHttpClient httpClient) {

        this.monitorRepository = monitorRepository;
        this.resultRepository = resultRepository;
        this.urlSafetyValidator = urlSafetyValidator;
        this.incidentService = incidentService;
        this.httpClient = httpClient;
    }

    public MonitoringResult checkNow(UUID monitorId) {

        ApiMonitor monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "API monitor not found: " + monitorId
                        ));

        return executeCheck(monitor);
    }

    @Scheduled(fixedDelay = 10000)
    public void runScheduledChecks() {

        List<ApiMonitor> monitors = monitorRepository.findAll();

        for (ApiMonitor monitor : monitors) {

            try {
                if (isCheckDue(monitor)) {
                    executeCheck(monitor);
                }
            } catch (Exception exception) {
                log.error(
                        "Monitoring failed for monitor {}",
                        monitor.getId(),
                        exception
                );
            }
        }
    }

    private boolean isCheckDue(ApiMonitor monitor) {

        var latestResult = resultRepository
                .findTopByMonitor_IdOrderByCheckedAtDesc(monitor.getId());

        if (latestResult.isEmpty()) {
            return true;
        }

        LocalDateTime lastChecked =
                latestResult.get().getCheckedAt();

        long elapsedSeconds =
                Duration.between(lastChecked, LocalDateTime.now())
                        .getSeconds();

        return elapsedSeconds >= monitor.getIntervalSeconds();
    }

    private MonitoringResult executeCheck(ApiMonitor monitor) {

        long startTime = System.nanoTime();

        MonitoringResult result = new MonitoringResult();
        result.setMonitor(monitor);

        try {
            // Validate the URL before creating the outbound request.
            urlSafetyValidator.validate(monitor.getUrl());

            HttpUriRequestBase request = new HttpUriRequestBase(
                    monitor.getMethod(),
                    URI.create(monitor.getUrl())
            );

            request.setHeader(
                    "User-Agent",
                    "TraceNest-Monitor/1.0"
            );

            request.setConfig(
                    RequestConfig.custom()
                            .setResponseTimeout(Timeout.ofSeconds(10))
                            .build()
            );

            int statusCode = httpClient.execute(
                    request,
                    response -> response.getCode()
            );

            result.setHttpStatusCode(statusCode);

            // Treat HTTP 2xx and 3xx as reachable.
            if (statusCode >= 200 && statusCode < 400) {
                result.setStatus("UP");
            } else {
                result.setStatus("DOWN");
                result.setErrorMessage(
                        "HTTP response status: " + statusCode
                );
            }

        } catch (SocketTimeoutException exception) {

            result.setStatus("DOWN");
            result.setErrorMessage("Request timed out");

        } catch (IOException exception) {

            result.setStatus("DOWN");
            result.setErrorMessage(
                    "Connection failed: " + safeMessage(exception)
            );

        }  catch (Exception exception) {

            result.setStatus("DOWN");
            result.setErrorMessage(safeMessage(exception));
        }

        long elapsedMs =
                (System.nanoTime() - startTime) / 1_000_000;

        result.setResponseTimeMs(elapsedMs);

        monitor.setStatus(result.getStatus());
        monitorRepository.save(monitor);

        MonitoringResult savedResult = resultRepository.save(result);

        incidentService.processMonitoringResult(
                monitor.getId(),
                savedResult.getStatus(),
                savedResult.getErrorMessage()
        );

        return savedResult;
    }

    private String safeMessage(Exception exception) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message.length() > 1000
                ? message.substring(0, 1000)
                : message;
    }
}
