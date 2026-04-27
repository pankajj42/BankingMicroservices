package com.banking.mail.service;

import com.banking.mail.config.MailProperties;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SmtpMailDeliveryClientTest {

    @Mock
    private JavaMailSender mailSender;

    private SmtpMailDeliveryClient smtpMailDeliveryClient;

    @BeforeEach
    void setUp() {
        MailProperties mailProperties = new MailProperties();
        mailProperties.setFrom("no-reply@test.local");
        smtpMailDeliveryClient = new SmtpMailDeliveryClient(mailSender, mailProperties);
    }

    @Test
    void send_sendsMimeMessage() throws Exception {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        smtpMailDeliveryClient.send(new MailMessage("user@example.com", "Subject", "<html>body</html>"));

        ArgumentCaptor<MimeMessage> messageCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        assertEquals("Subject", messageCaptor.getValue().getSubject());
        assertEquals("user@example.com", messageCaptor.getValue().getAllRecipients()[0].toString());
        assertEquals("no-reply@test.local", messageCaptor.getValue().getFrom()[0].toString());
    }
}

