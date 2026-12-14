
package com.tracenest.backend.projection;

import java.time.LocalDateTime;

public interface WebhookHourlyStatsProjection {

    LocalDateTime getHour();

    Long getEventCount();
}
