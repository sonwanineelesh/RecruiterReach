package com.jobmailer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * One recipient. "fields" holds per-recipient placeholder values
 * (e.g. company, role, recruiterName) and overrides the common fields.
 */
public record RecipientDto(
        @NotBlank @Email String email,
        Map<String, String> fields
) {}
