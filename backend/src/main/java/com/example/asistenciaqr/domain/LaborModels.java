package com.example.asistenciaqr.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class LaborModels {
    private LaborModels() {}

    public record Worker(String dni, String nombre, String codigo, String correo, String nombres,
                         String apellidos, Long areaId, Long cargoId, String area, String cargo,
                         String prefijo, String telefono, String distrito, String direccion,
                         boolean activa, boolean activada, UUID foto, UUID fotoOficial,
                         boolean carneVigente, boolean lector, String distritoId) {}

    public record WorkerPage(List<Worker> personas, long total, int pagina, int tamano) {}
    public record Draft(String dni, String nombres, String apellidos, String correo,
                        Long areaId, Long cargoId, String prefijo, String telefono, String distrito,
                        String direccion, String distritoId) {
        public String fullName() { return (nombres + " " + apellidos).strip(); }

        public Draft withDistrict(String id, String name) {
            return new Draft(dni, nombres, apellidos, correo, areaId, cargoId, prefijo, telefono, name, direccion, id);
        }
    }

    public record CatalogItem(long id, String nombre) {}
    public record PhonePrefix(String prefijo, String pais, List<String> regiones, List<Integer> longitudes,
                              String patronNacional, String ayuda) {
        public boolean accepts(String number) {
            return longitudes.contains(number.length()) && number.length() + prefijo.length() - 1 <= 15
                    && number.matches("[0-9]+") && (patronNacional == null || number.matches(patronNacional));
        }
    }
    public record District(String id, String nombre, String provincia, String region) {}
    public record Format(short id, float anchoMm, float altoMm, String marca) {}
    public record Card(UUID id, String dni, UUID foto, byte[] pdf, Instant revocadoEn) {}
    public record Invitation(UUID id, String dni, String correo, Instant venceEn, Instant utilizadaEn,
                             Instant revocadaEn, boolean restablecimiento) {}
    public record MailJob(UUID id, String correo, byte[] tokenProtegido, byte[] pdf, Instant venceEn) {}
    public record Delivery(String estado, Instant venceEn, String enlaceDePrueba, String mensaje) {}
    public record Link(String dni, Instant venceEn, String ip) {}
    public record MobileCode(String dni, Instant venceEn, Instant usadoEn, String ip) {}
    public record Login(String dni, String nombre, String rol, String token, Instant venceEn,
                        List<String> permisos, String vinculoQr) {}

    public enum MarkType { ENTRADA, SALIDA }
    public enum Source { CELULAR, CARNE }

    public record Location(double latitud, double longitud, double precision) {}
    public record Policy(long id, String sede, String zona, double latitud, double longitud,
                         int radio, LocalTime inicio, LocalTime fin, int anticipacion, int tolerancia) {}
    public record Day(int dia, LocalTime entrada, LocalTime salida, LocalTime pausaInicio, LocalTime pausaFin) {}
    public record Schedule(long id, LocalDate vigenteDesde, List<Day> dias) {}
    public record Shift(long horarioId, LocalDate fecha, LocalTime entrada, LocalTime salida) {}
    public record CardCheck(String dni, UUID carne, String operador, LocalDate fecha, MarkType tipo, Instant venceEn) {}
    public record Mark(long id, String dni, String nombre, LocalDate fecha, MarkType tipo, Instant registradaEn,
                       int minutosTarde, Source origen, String ipPuesto, String ipTrabajador,
                       String cargo, String area) {}
    public record Pending(String confirmacion, String dni, String nombre, String cargo,
                          String area, UUID foto, MarkType tipo) {}
    public record Scan(Mark marca, Pending confirmar) {}
    public record History(String dni, String trabajador, String area, String cargo, LocalDate fecha, String estado,
                          Mark entrada, Mark salida) {}
    public record Summary(List<History> registros, long aTiempo, long tardanzas, long inasistencias,
                          long programados) {}
}
