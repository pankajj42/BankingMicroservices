package com.banking.mail.service;

public record MailMessage(String to, String subject, String htmlBody) {
}

