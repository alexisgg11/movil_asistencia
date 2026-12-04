package com.example.asistenciaqr.document;

import com.example.asistenciaqr.model.legacy.AttendanceModels.Jornada;
import com.example.asistenciaqr.model.legacy.AttendanceModels.ReportRow;
import java.time.Instant;
import java.util.List;

public interface AttendanceReport {
    byte[] create(Jornada jornada, Instant closedAt, List<ReportRow> rows);
}
