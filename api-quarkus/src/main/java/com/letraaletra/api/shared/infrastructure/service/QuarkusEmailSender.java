package com.letraaletra.api.shared.infrastructure.service;

import com.letraaletra.api.shared.application.port.EmailSenderService;
import com.letraaletra.api.shared.domain.exception.EmailSendException;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Port Quarkus do {@code SpringEmailSender}: envia HTML via
 * quarkus-mailer (config por profile). Falha -> {@link EmailSendException},
 * mesmo comportamento do Spring (log + excecao de dominio).
 */
@ApplicationScoped
public class QuarkusEmailSender implements EmailSenderService {

    private static final Logger LOG = LoggerFactory.getLogger(QuarkusEmailSender.class);

    @jakarta.inject.Inject
    ReactiveMailer reactiveMailer;

    @ConfigProperty(name = "quarkus.mailer.from")
    java.util.Optional<String> from;

    // Espelho do SpringEmailSender (@Value spring.mail.username + setFrom):
    // sem from explicito, o remetente e o username SMTP configurado.
    @ConfigProperty(name = "quarkus.mailer.username")
    java.util.Optional<String> username;

    @Override
    public void send(String recipient, String subject, String body) {
        try {
            Mail mail = Mail.withHtml(recipient, subject, body);
            if (from.isPresent() && !from.get().isBlank()) {
                mail.setFrom(from.get());
            } else if (username.isPresent() && !username.get().isBlank()) {
                mail.setFrom(username.get());
            }
            reactiveMailer.send(mail).await().indefinitely();
        } catch (Exception e) {
            LOG.error("Error to send email to: {}; Error:", recipient, e);
            throw new EmailSendException();
        }
    }
}
