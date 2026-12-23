package com.example.benefit.inquiry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 1:1 문의 첫 답변을 회원이 적은 메일 주소(replyEmail)로 보낸다 (API-124·관리자 답변).
 * 답변이 커밋된 뒤 다른 스레드에서 보내므로 메일이 늦거나 실패해도 답변 등록에는 영향이 없다.
 * SMTP 설정(spring.mail.host)이 없으면 보내지 않는다 — 알림함 알림(InquiryAnswerNotifier)은 그대로 남는다.
 * 실패하면 한 번 더 시도하고, 그래도 안 되면 경고 로그만 남긴다.
 */
@Component
public class InquiryAnswerMailer {

    static final int MAX_ATTEMPTS = 2;
    static final String SERVICE_NAME = "혜택바로";
    private static final int QUESTION_PREVIEW = 300;
    private static final Logger log = LoggerFactory.getLogger(InquiryAnswerMailer.class);

    private final InquiryRepository repository;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public InquiryAnswerMailer(InquiryRepository repository, ObjectProvider<JavaMailSender> mailSender,
                               @Value("${benefit.mail.from:}") String from,
                               @Value("${spring.mail.username:}") String username) {
        this.repository = repository;
        this.mailSender = mailSender;
        this.from = from == null || from.isBlank() ? username : from;
    }

    @Async
    @TransactionalEventListener
    public void on(InquiryAnsweredEvent event) {
        send(event.inquiryId());
    }

    /** 보냈으면 true. 받을 주소·답변·메일 설정이 없거나 실패하면 false. */
    @Transactional(readOnly = true)
    public boolean send(Long inquiryId) {
        InquiryEntity inquiry = repository.findById(inquiryId).orElse(null);
        if (inquiry == null || inquiry.getReplyEmail() == null || inquiry.getAnswer() == null) {
            return false;
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.info("Mail not configured — inquiry answer mail skipped inquiryId={}", inquiryId);
            return false;
        }
        SimpleMailMessage message = message(inquiry);
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                sender.send(message);
                return true;
            } catch (MailException e) {
                log.warn("Inquiry answer mail failed inquiryId={} attempt={}", inquiryId, attempt, e);
            }
        }
        return false;
    }

    SimpleMailMessage message(InquiryEntity inquiry) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (from != null && !from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(inquiry.getReplyEmail());
        message.setSubject("[" + SERVICE_NAME + "] 문의하신 「" + oneLine(inquiry.getTitle()) + "」에 답변이 등록됐어요");
        message.setText("""
                안녕하세요, %s예요.
                문의하신 내용에 답변을 드려요.

                [문의] %s
                %s

                [답변]
                %s

                답변은 %s > 마이페이지 > 1:1 문의에서도 볼 수 있어요.
                이 메일은 보내기 전용이에요. 더 궁금한 점은 서비스에서 문의해 주세요.
                """.formatted(SERVICE_NAME, oneLine(inquiry.getTitle()), preview(inquiry.getContent()),
                inquiry.getAnswer(), SERVICE_NAME));
        return message;
    }

    /** 제목은 한 줄로(줄바꿈으로 메일 머리글이 깨지지 않게). */
    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("[\\r\\n]+", " ").strip();
    }

    private static String preview(String content) {
        if (content == null) {
            return "";
        }
        String trimmed = content.strip();
        return trimmed.length() <= QUESTION_PREVIEW ? trimmed : trimmed.substring(0, QUESTION_PREVIEW) + "…";
    }
}
