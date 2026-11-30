package com.jobmailer.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.Map;

public record SendRequest(
        @NotBlank String subject,
        @NotBlank String body,
        Map<String, String> commonFields,
        @NotEmpty List<@Valid RecipientDto> recipients,
        boolean fixedTemplate,
        String senderEmail,
        String senderPassword
) {}
