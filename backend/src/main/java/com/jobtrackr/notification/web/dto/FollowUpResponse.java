package com.jobtrackr.notification.web.dto;

import java.time.LocalDate;
import java.util.UUID;

public record FollowUpResponse(UUID applicationId, String company, String role, LocalDate appliedOn,
        long daysWaiting, boolean reminderSent) {
}
