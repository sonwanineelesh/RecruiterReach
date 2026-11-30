package com.jobmailer.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

@Service
public class MailService {

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String host;

    @Value("${spring.mail.port:587}")
    private int port;

    public void send(String to, String subject, String body, byte[] attachment, String attachmentName,
                     String senderEmail, String senderPassword)
            throws MessagingException {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(senderEmail.trim());
        sender.setPassword(senderPassword.replaceAll("\\s", ""));

        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.smtp.auth", "true");
        properties.put("mail.smtp.starttls.enable", "true");

        MimeMessage message = sender.createMimeMessage();
        boolean hasAttachment = attachment != null && attachment.length > 0;
        MimeMessageHelper helper = new MimeMessageHelper(message, hasAttachment, StandardCharsets.UTF_8.name());
        helper.setFrom(senderEmail);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(body, false);
        if (hasAttachment) {
            helper.addAttachment(attachmentName, new ByteArrayResource(attachment));
        }
        sender.send(message);
    }
}
