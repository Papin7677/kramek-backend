package cz.kramek.notification.internal;

import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import cz.kramek.notification.Mailer;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Component
@Profile("!demo")          // the public demo must never email strangers
class SmtpMailer implements Mailer {
    private final JavaMailSender mail;

    SmtpMailer(JavaMailSender mail) { this.mail = mail; }

    @Override
    public void send(String to, String subject, String html) {
        try {
            MimeMessage msg = mail.createMimeMessage();
            var helper = new MimeMessageHelper(msg, "UTF-8");
            helper.setFrom("obchod@kramek.example");
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            mail.send(msg);
        } catch (MessagingException e) {
            throw new IllegalStateException("Email \"" + subject + "\" failed", e);   // no address in the log
        }
    }
}
