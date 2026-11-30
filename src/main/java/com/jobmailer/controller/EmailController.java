package com.jobmailer.controller;

import com.jobmailer.dto.PreviewResponse;
import com.jobmailer.dto.RecipientDto;
import com.jobmailer.dto.SendRequest;
import com.jobmailer.dto.SendResult;
import com.jobmailer.service.MailService;
import com.jobmailer.service.TemplateService;
import com.jobmailer.service.TemplateService.Rendered;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api/emails")
public class EmailController {

    private static final Logger log = LoggerFactory.getLogger(EmailController.class);
    private static final String FIXED_BODY = """
            Hi team,

            I am a Senior Java Developer with the skill set of Java, Spring Boot, Kafka, MySQL, and other related skills.

            I am interested in opportunities where I can contribute my experience and skills.  Please find my resume attached for your consideration. I would be glad to discuss how I can contribute to your team.

            Thanks and regards,
            {{senderName}}""";

    private final TemplateService templates;
    private final MailService mail;
    private final long delayMs;
    private final int maxRecipients;
    private final String configuredSenderEmail;
    private final String configuredSenderPassword;

    public EmailController(TemplateService templates,
                           MailService mail,
                           @Value("${app.mail.delay-ms}") long delayMs,
                           @Value("${app.mail.max-recipients}") int maxRecipients,
                           @Value("${spring.mail.username:}") String configuredSenderEmail,
                           @Value("${spring.mail.password:}") String configuredSenderPassword) {
        this.templates = templates;
        this.mail = mail;
        this.delayMs = delayMs;
        this.maxRecipients = maxRecipients;
        this.configuredSenderEmail = configuredSenderEmail;
        this.configuredSenderPassword = configuredSenderPassword;
        if (delayMs < 0) {
            throw new IllegalArgumentException("app.mail.delay-ms must be zero or greater.");
        }
        if (maxRecipients < 1) {
            throw new IllegalArgumentException("app.mail.max-recipients must be at least 1.");
        }
    }

    /** Renders the email for the first recipient so you can check it before sending. */
    @PostMapping("/preview")
    public PreviewResponse preview(@Valid @RequestBody SendRequest request) {
        RecipientDto first = request.recipients().get(0);
        Map<String, String> values = mergeValues(request.commonFields(), first);
        Rendered subject = templates.render(subjectTemplate(request), values);
        Rendered body = templates.render(bodyTemplate(request), values);
        Set<String> missing = new LinkedHashSet<>(subject.missing());
        missing.addAll(body.missing());
        return new PreviewResponse(first.email(), subject.text(), body.text(), List.copyOf(missing));
    }

    /** Sends one personalised email per recipient. Optional resume is attached to every mail. */
    @PostMapping(value = "/send", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<SendResult> send(@Valid @RequestPart("request") SendRequest request,
                                 @RequestPart(value = "resume", required = false) MultipartFile resume)
            throws IOException {

        boolean requestEmailProvided = request.senderEmail() != null && !request.senderEmail().isBlank();
        boolean requestPasswordProvided = request.senderPassword() != null && !request.senderPassword().isBlank();
        if (requestEmailProvided != requestPasswordProvided) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide both sender Gmail address and App Password.");
        }
        String senderEmail = requestEmailProvided ? request.senderEmail().trim() : configuredSenderEmail;
        String senderPassword = requestPasswordProvided ? request.senderPassword() : configuredSenderPassword;
        if (senderEmail.isBlank() || senderPassword.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter Gmail credentials or configure MAIL_USERNAME and MAIL_PASSWORD in the backend .env file.");
        }

        List<RecipientDto> recipients = dedupe(request.recipients());
        if (recipients.size() > maxRecipients) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Too many recipients (" + recipients.size() + "). Limit is " + maxRecipients + " per batch.");
        }

        byte[] attachment = (resume != null && !resume.isEmpty()) ? resume.getBytes() : null;
        String attachmentName = resume != null ? resume.getOriginalFilename() : null;

        List<SendResult> results = new ArrayList<>();
        for (int i = 0; i < recipients.size(); i++) {
            RecipientDto r = recipients.get(i);
            results.add(sendOne(request, r, attachment, attachmentName, senderEmail, senderPassword));
            if (i < recipients.size() - 1 && !pause()) {
                for (int remaining = i + 1; remaining < recipients.size(); remaining++) {
                    results.add(new SendResult(recipients.get(remaining).email(), false,
                            "Not sent because the batch was interrupted. Retry this recipient."));
                }
                break;
            }
        }
        return results;
    }

    private SendResult sendOne(SendRequest request, RecipientDto r, byte[] attachment, String attachmentName,
                               String senderEmail, String senderPassword) {
        Map<String, String> values = mergeValues(request.commonFields(), r);
        Rendered subject = templates.render(subjectTemplate(request), values);
        Rendered body = templates.render(bodyTemplate(request), values);

        Set<String> missing = new LinkedHashSet<>(subject.missing());
        missing.addAll(body.missing());
        if (!missing.isEmpty()) {
            return new SendResult(r.email(), false, "Skipped. Missing values for: " + String.join(", ", missing));
        }
        try {
            mail.send(r.email(), subject.text(), body.text(), attachment, attachmentName,
                    senderEmail, senderPassword);
            return new SendResult(r.email(), true, "Sent");
        } catch (MailAuthenticationException e) {
            log.warn("Mail authentication failed for recipient {}", r.email(), e);
            return new SendResult(r.email(), false,
                    "Authentication failed. Check the sender email and Gmail App Password.");
        } catch (MailException e) {
            log.warn("Mail provider rejected delivery for recipient {}", r.email(), e);
            return new SendResult(r.email(), false,
                    "The mail provider could not deliver this email. Check the recipient and mail settings.");
        } catch (jakarta.mail.MessagingException e) {
            log.warn("Could not prepare email for recipient {}", r.email(), e);
            return new SendResult(r.email(), false,
                    "The email could not be prepared. Check the recipient and uploaded attachment.");
        }
    }

    /** Common fields first, then per-recipient fields override when non-blank. */
    private Map<String, String> mergeValues(Map<String, String> common, RecipientDto r) {
        Map<String, String> values = new HashMap<>();
        if (common != null) values.putAll(common);
        if (r.fields() != null) {
            r.fields().forEach((k, v) -> {
                if (v != null && !v.isBlank()) values.put(k, v);
            });
        }
        String recruiterName = values.get("recruiterName");
        if (recruiterName == null || recruiterName.isBlank()) values.put("recruiterName", "Hiring Team");
        String senderName = values.get("senderName");
        if (senderName == null || senderName.isBlank()) values.put("senderName", "");
        return values;
    }

    private String subjectTemplate(SendRequest request) {
        return request.subject();
    }

    private String bodyTemplate(SendRequest request) {
        return request.fixedTemplate() ? FIXED_BODY : request.body();
    }

    private List<RecipientDto> dedupe(List<RecipientDto> list) {
        Map<String, RecipientDto> unique = new LinkedHashMap<>();
        for (RecipientDto r : list) unique.putIfAbsent(r.email().trim().toLowerCase(), r);
        return new ArrayList<>(unique.values());
    }

    private boolean pause() {
        if (delayMs == 0) return true;
        try {
            Thread.sleep(delayMs);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
