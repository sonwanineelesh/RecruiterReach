package com.jobmailer.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces {{placeholder}} tokens with values.
 * Names are letters/digits/underscore, e.g. {{company}}, {{expectedCtc}}.
 */
@Service
public class TemplateService {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*(\\w+)\\s*}}");

    public record Rendered(String text, Set<String> missing) {}

    public Rendered render(String template, Map<String, String> values) {
        Set<String> missing = new LinkedHashSet<>();
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String value = values.get(key);
            if (value == null || value.isBlank()) {
                missing.add(key);
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
            } else {
                m.appendReplacement(out, Matcher.quoteReplacement(value.trim()));
            }
        }
        m.appendTail(out);
        return new Rendered(out.toString(), missing);
    }
}
