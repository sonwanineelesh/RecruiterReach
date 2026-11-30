package com.jobmailer.dto;

import java.util.List;

public record ApiErrorResponse(String message, List<String> details) {}
