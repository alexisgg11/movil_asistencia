package com.example.asistenciaqr.model.legacy;

import java.time.Instant;

public final class AccessModels {
    private AccessModels() {}

    public enum Role { ADMINISTRADOR, PERSONA, PORTERO }

    public record Account(String dni, String nombre, String passwordHash, Role rol, boolean activa) {
        public Person person() {
            return new Person(dni, nombre, activa);
        }
    }

    public record Person(String dni, String nombre, boolean activa) {}

    public record Session(String dni, String nombre, Role rol, String token, Instant venceEn) {}
}
