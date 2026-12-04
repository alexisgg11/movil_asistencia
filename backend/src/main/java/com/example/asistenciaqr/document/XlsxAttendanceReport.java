package com.example.asistenciaqr.document;

import com.example.asistenciaqr.document.AttendanceReport;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Jornada;
import com.example.asistenciaqr.model.legacy.AttendanceModels.ReportRow;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import static com.example.asistenciaqr.model.legacy.AttendanceModels.ZONE;

@Component
public class XlsxAttendanceReport implements AttendanceReport {
    @Override
    public byte[] create(Jornada jornada, Instant closedAt, List<ReportRow> rows) {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            CellStyle heading = workbook.createCellStyle();
            heading.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var font = workbook.createFont();
            font.setColor(IndexedColors.WHITE.getIndex());
            font.setBold(true);
            heading.setFont(font);

            var formats = workbook.createDataFormat();
            CellStyle dateTime = workbook.createCellStyle();
            dateTime.setDataFormat(formats.getFormat("dd/mm/yyyy hh:mm:ss"));
            CellStyle ratio = workbook.createCellStyle();
            ratio.setDataFormat(formats.getFormat("0.0%"));

            int present = (int) rows.stream().filter(row -> row.registradaEn() != null).count();
            Sheet summary = workbook.createSheet("Resumen");
            header(summary, heading, "Jornada", "Inicio (Lima)", "Cierre (Lima)", "Convocados",
                    "Presentes", "Ausentes", "Asistencia");
            Row totals = summary.createRow(1);
            totals.createCell(0).setCellValue(jornada.nombre());
            timestamp(totals, 1, jornada.abiertaEn(), dateTime);
            timestamp(totals, 2, closedAt, dateTime);
            totals.createCell(3).setCellValue(rows.size());
            totals.createCell(4).setCellValue(present);
            totals.createCell(5).setCellValue(rows.size() - present);
            var percent = totals.createCell(6);
            percent.setCellStyle(ratio);
            if (!rows.isEmpty()) {
                percent.setCellValue((double) present / rows.size());
            }
            widths(summary, 38, 25, 25, 16, 14, 14, 15);

            Sheet attendance = workbook.createSheet("Asistencias");
            header(attendance, heading, "DNI", "Persona", "Estado", "Marcación (Lima)");
            int index = 1;
            for (ReportRow entry : rows) {
                Row row = attendance.createRow(index++);
                row.createCell(0).setCellValue(entry.dni());
                row.createCell(1).setCellValue(entry.nombre());
                row.createCell(2).setCellValue(entry.registradaEn() == null ? "Ausente" : "Presente");
                if (entry.registradaEn() != null) {
                    timestamp(row, 3, entry.registradaEn(), dateTime);
                }
            }
            widths(attendance, 15, 44, 16, 25);
            attendance.setAutoFilter(new CellRangeAddress(0, index - 1, 0, 3));
            workbook.getProperties().getCoreProperties().setTitle("Reporte de asistencia QR");
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo generar el reporte de asistencia.", ex);
        }
    }

    private static void header(Sheet sheet, CellStyle style, String... labels) {
        Row row = sheet.createRow(0);
        row.setHeightInPoints(24);
        for (int column = 0; column < labels.length; column++) {
            var cell = row.createCell(column);
            cell.setCellValue(labels[column]);
            cell.setCellStyle(style);
        }
        sheet.createFreezePane(0, 1);
    }

    private static void timestamp(Row row, int column, Instant instant, CellStyle style) {
        var cell = row.createCell(column);
        cell.setCellValue(instant.atZone(ZONE).toLocalDateTime());
        cell.setCellStyle(style);
    }

    private static void widths(Sheet sheet, int... widths) {
        for (int column = 0; column < widths.length; column++) {
            sheet.setColumnWidth(column, widths[column] * 256);
        }
    }
}
