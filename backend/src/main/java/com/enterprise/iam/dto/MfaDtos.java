package com.enterprise.iam.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class MfaDtos {

    private MfaDtos() {
    }

    public record SetupResponse(String secret, String otpauthUri) {
    }

    public record StatusResponse(boolean enabled) {
    }

    public record CodeRequest(@NotBlank @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits") String code) {
    }

    public record DisableRequest(
            @NotBlank @Size(max = 128) String password,
            @NotBlank @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits") String code) {
    }
}
