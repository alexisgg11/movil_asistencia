package com.example.asistenciaqr.domain;

import com.example.asistenciaqr.domain.AttendanceModels.Jornada;
import com.example.asistenciaqr.domain.AttendanceModels.ReportRow;
import java.time.Instant;
import java.util.List;

public interface AttendanceReport {
    byte[] create(Jornada jornada, Instant closedAt, List<ReportRow> rows);
}
