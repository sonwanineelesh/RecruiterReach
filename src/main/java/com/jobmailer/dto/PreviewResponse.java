package com.jobmailer.dto;

import java.util.List;

public record PreviewResponse(String email, String subject, String body, List<String> missingPlaceholders) {}
