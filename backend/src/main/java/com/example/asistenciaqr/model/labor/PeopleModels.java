package com.example.asistenciaqr.model.labor;

import java.util.List;
import java.util.UUID;

public final class PeopleModels {
    private PeopleModels() {}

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
}
