package com.example.asistenciaqr.repository;

import com.example.asistenciaqr.model.legacy.AttendanceModels.DayStats;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Entry;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Jornada;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Participant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.PersonalQrGrant;
import com.example.asistenciaqr.model.legacy.AttendanceModels.ReportRow;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Summary;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceStore {
    Optional<Jornada> createJornada(String name, LocalDate date, Instant start, Instant end);
    int snapshotRoster(long jornadaId);
    Optional<Summary> activeJornada(Instant now);
    Optional<Jornada> lockJornadaForMark(long id);
    Optional<Jornada> lockJornadaForClose(long id);
    Optional<Long> expiredJornadaId(Instant now);
    void closeJornada(long id, Instant closedAt, byte[] report);
    Optional<Instant> savePersonalQr(String tokenHash, String sessionHash, Instant now, Instant expiresAt);
    Optional<PersonalQrGrant> findPersonalQr(String tokenHash);
    Optional<PersonalQrGrant> lockPersonalQr(String tokenHash);
    void usePersonalQr(String tokenHash, long jornadaId);
    void deleteExpiredQr(Instant now);
    Optional<Participant> lockEligiblePerson(long jornadaId, String dni);
    boolean insertMark(long jornadaId, String dni, Instant now);
    Instant markedAt(long jornadaId, String dni);
    List<Entry> personalHistory(String dni);
    List<Summary> summaries(LocalDate date);
    List<DayStats> dailyStats(LocalDate start, LocalDate end);
    int countActivePeople();
    List<ReportRow> reportRows(long jornadaId);
    Optional<byte[]> findReport(long jornadaId);
}
