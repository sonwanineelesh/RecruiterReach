package com.jobmailer.dto;

public record SendResult(String email, boolean success, String message) {}
