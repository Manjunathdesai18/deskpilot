package dev.deskpilot.notifications;

import dev.deskpilot.tickets.TicketRepliedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ReplyEmailNotifier {

    private static final Logger log = LoggerFactory.getLogger(ReplyEmailNotifier.class);

    private final JavaMailSender mailSender;
    private final boolean emailEnabled;
    private final String from;

    public ReplyEmailNotifier(JavaMailSender mailSender,
                              @Value("${deskpilot.notifications.email-enabled:false}") boolean emailEnabled,
                              @Value("${deskpilot.notifications.from:support@deskpilot.dev}") String from) {
        this.mailSender = mailSender;
        this.emailEnabled = emailEnabled;
        this.from = from;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReply(TicketRepliedEvent event) {
        if (event.internal()) {
            return;
        }
        if (!emailEnabled) {
            log.info("Email delivery disabled; would have replied to {} about '{}'",
                    event.requesterEmail(), event.subject());
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(event.requesterEmail());
            message.setSubject("Re: " + event.subject());
            message.setText(event.body() + "\n\n— " + event.agentName() + ", DeskPilot Support");
            mailSender.send(message);
        } catch (Exception ex) {
            log.warn("Could not send reply email for ticket {}: {}", event.ticketId(), ex.getMessage());
        }
    }
}
