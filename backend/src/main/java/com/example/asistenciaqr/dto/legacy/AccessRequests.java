package com.example.asistenciaqr.dto.legacy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AccessRequests {
    private AccessRequests() {}

    public record Credentials(@NotBlank @Pattern(regexp = "[0-9]{8}") String dni,
                              @NotBlank @Size(max = 128) String password) {}
}
