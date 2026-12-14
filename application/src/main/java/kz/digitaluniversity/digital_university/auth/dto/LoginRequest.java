package kz.digitaluniversity.digital_university.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank @JsonAlias("email") String username, @NotBlank String password) {}
