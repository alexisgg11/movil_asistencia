package com.example.asistenciaqr.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "LEGACY_JOBS_ENABLED", havingValue = "true", matchIfMissing = true)
public class ScheduledAttendance {
    private final AttendanceService attendance;
    private final AccessService access;

    public ScheduledAttendance(AttendanceService attendance, AccessService access) {
        this.attendance = attendance;
        this.access = access;
    }

    @Scheduled(fixedDelay = 5000)
    public void closeJornadaIfExpired() {
        attendance.closeIfExpired();
    }

    @Scheduled(fixedDelay = 60000)
    public void removeExpiredCredentials() {
        attendance.cleanExpiredQr();
        access.cleanExpiredSessions();
    }
}
