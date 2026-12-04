package com.example.asistenciaqr.document;

import com.example.asistenciaqr.model.labor.AttendanceModels.History;
import com.example.asistenciaqr.model.labor.AttendanceModels.Mark;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.example.asistenciaqr.model.labor.ScheduleModels.Schedule;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

@Component
public class LaborExports {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Locale SPANISH = Locale.forLanguageTag("es-PE");
    private static final PDType1Font FONT = new PDType1Font(FontName.HELVETICA);
    private static final PDType1Font TITLE = new PDType1Font(FontName.HELVETICA_BOLD);

    public byte[] excel(List<History> rows, ZoneId zone) {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Asistencias");
            var formats = workbook.createDataFormat();
            CellStyle date = workbook.createCellStyle(), hour = workbook.createCellStyle();
            date.setDataFormat(formats.getFormat("dd/mm/yyyy"));
            hour.setDataFormat(formats.getFormat("hh:mm:ss"));
            String[] columns = {"DNI", "Trabajador", "Área", "Cargo", "Fecha", "Estado", "Entrada", "Salida", "Origen"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < columns.length; i++) header.createCell(i).setCellValue(columns[i]);
            int index = 1;
            for (History data : rows) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(data.dni());
                row.createCell(1).setCellValue(data.trabajador());
                row.createCell(2).setCellValue(data.area());
                row.createCell(3).setCellValue(data.cargo());
                row.createCell(4).setCellValue(data.fecha().atStartOfDay());
                row.getCell(4).setCellStyle(date);
                row.createCell(5).setCellValue(status(data.estado()));
                writeHour(row, 6, data.entrada(), zone, hour);
                writeHour(row, 7, data.salida(), zone, hour);
                if (data.entrada() != null) row.createCell(8).setCellValue(data.entrada().origen().name());
            }
            sheet.createFreezePane(0, 1);
            int[] widths = {13, 32, 22, 24, 14, 19, 13, 13, 13};
            for (int col = 0; col < widths.length; col++) sheet.setColumnWidth(col, widths[col] * 256);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el Excel.", ex);
        }
    }

    public byte[] schedule(Worker worker, Schedule schedule) {
        List<String> lines = new ArrayList<>();
        lines.add("Vigente desde " + schedule.vigenteDesde());
        if (worker.area() != null) lines.add(worker.area() + (worker.cargo() == null ? "" : "   " + worker.cargo()));
        lines.add("");
        for (DayOfWeek weekDay : DayOfWeek.values()) {
            var day = schedule.dias().stream().filter(value -> value.dia() == weekDay.getValue()).findFirst().orElse(null);
            String name = weekDay.getDisplayName(TextStyle.FULL, SPANISH);
            String hours = day == null ? "Descanso" : day.entrada() + " - " + day.salida();
            if (day != null && day.pausaInicio() != null) hours += "   Pausa " + day.pausaInicio() + " - " + day.pausaFin();
            lines.add(name + "     " + hours);
        }
        return lines("Horario semanal", worker.nombre(), lines);
    }

    public byte[] pdf(List<History> rows, ZoneId zone, LocalDate start, LocalDate end) {
        List<String> lines = new ArrayList<>();
        if (rows.isEmpty()) lines.add("Sin asistencias en este período.");
        for (History row : rows) {
            lines.add(row.fecha() + "    " + row.trabajador() + "    " + status(row.estado()));
            if (row.entrada() != null || row.salida() != null) {
                lines.add("    Entrada " + display(row.entrada(), zone) + "    Salida " + display(row.salida(), zone));
            }
        }
        return lines("Reporte de asistencias", start + " al " + end, lines);
    }

    private static void writeHour(Row row, int index, Mark mark, ZoneId zone, CellStyle format) {
        if (mark == null) return;
        var cell = row.createCell(index);
        cell.setCellValue(mark.registradaEn().atZone(zone).toLocalTime().toNanoOfDay() / 86_400_000_000_000.0);
        cell.setCellStyle(format);
    }

    private static String display(Mark mark, ZoneId zone) {
        return mark == null ? "--" : TIME.format(mark.registradaEn().atZone(zone));
    }

    private static String status(String value) {
        return switch (value) {
            case "ASISTENCIA" -> "Asistencia";
            case "TARDANZA" -> "Tardanza";
            case "INASISTENCIA" -> "Inasistencia";
            default -> "Por marcar";
        };
    }

    private static byte[] lines(String title, String subtitle, List<String> lines) {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            int pageSize = 42;
            for (int first = 0; first < lines.size(); first += pageSize) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                try (var out = new PDPageContentStream(document, page)) {
                    out.setNonStrokingColor(.06f, .18f, .31f);
                    write(out, TITLE, title, 22, 795);
                    write(out, FONT, subtitle, 13, 768);
                    int limit = Math.min(lines.size(), first + pageSize);
                    for (int index = first; index < limit; index++) {
                        write(out, FONT, lines.get(index), 11, 730 - 16f * (index - first));
                    }
                }
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el PDF.", ex);
        }
    }

    private static void write(PDPageContentStream out, PDType1Font font, String raw, float size, float y) throws IOException {
        String value = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFC)
                .replaceAll("[^\\x20-\\x7e\\xa0-\\xff]", " ");
        float width = font.getStringWidth(value) / 1000;
        out.beginText();
        out.setFont(font, width == 0 ? size : Math.min(size, 510 / width));
        out.newLineAtOffset(40, y);
        out.showText(value);
        out.endText();
    }
}
