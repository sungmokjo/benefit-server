package com.example.benefit.inquiry;

import com.example.benefit.inquiry.dto.Inquiry;
import com.example.benefit.inquiry.dto.InquiryCreateRequest;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 문의 답장 메일: 주소 저장·검증, 답변 후 메일 내용, 주소 없으면 안 보냄, 실패 시 한 번 더.
 * 테스트 트랜잭션은 커밋되지 않아 이벤트 대신 send를 직접 부른다.
 */
@SpringBootTest
@Transactional
class InquiryReplyEmailTest {

    @MockitoBean JavaMailSender mailSender;
    @Autowired InquiryService inquiryService;
    @Autowired InquiryAnswerMailer mailer;
    @Autowired Validator validator;

    @Test
    void reply_email_is_saved_and_validated() {
        Inquiry withMail = inquiryService.create(91L,
                new InquiryCreateRequest("ETC", "로그인이 안 돼요", "내용", " me@example.com "));
        Inquiry withoutMail = inquiryService.create(91L, new InquiryCreateRequest("ETC", "문의", "내용", "  "));

        assertThat(withMail.replyEmail()).isEqualTo("me@example.com");
        assertThat(withoutMail.replyEmail()).isNull();
        assertThat(validator.validate(new InquiryCreateRequest("ETC", "t", "c", "not-an-email"))).isNotEmpty();
        assertThat(validator.validate(new InquiryCreateRequest("ETC", "t", "c", null))).isEmpty();
    }

    @Test
    void answer_mail_has_question_and_answer() {
        Inquiry inquiry = inquiryService.create(92L,
                new InquiryCreateRequest("ACCOUNT", "로그인이\n안 돼요", "카카오 로그인이 계속 실패해요", "me@example.com"));
        inquiryService.answer(inquiry.inquiryId(), "다시 시도해 보시고 안 되면 알려 주세요.");

        assertThat(mailer.send(inquiry.inquiryId())).isTrue();

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage sent = captor.getValue();
        assertThat(sent.getTo()).containsExactly("me@example.com");
        assertThat(sent.getSubject()).isEqualTo("[혜택바로] 문의하신 「로그인이 안 돼요」에 답변이 등록됐어요");
        assertThat(sent.getText()).contains("카카오 로그인이 계속 실패해요", "다시 시도해 보시고 안 되면 알려 주세요.");
    }

    @Test
    void no_mail_without_address_or_answer_and_retries_once_on_failure() {
        Inquiry noAddress = inquiryService.create(93L, new InquiryCreateRequest("ETC", "문의", "내용"));
        inquiryService.answer(noAddress.inquiryId(), "답변");
        Inquiry notAnswered = inquiryService.create(93L, new InquiryCreateRequest("ETC", "문의", "내용", "a@b.com"));

        assertThat(mailer.send(noAddress.inquiryId())).isFalse();
        assertThat(mailer.send(notAnswered.inquiryId())).isFalse();
        verify(mailSender, never()).send(any(SimpleMailMessage.class));

        Inquiry failing = inquiryService.create(93L, new InquiryCreateRequest("ETC", "문의", "내용", "a@b.com"));
        inquiryService.answer(failing.inquiryId(), "답변");
        willThrow(new MailSendException("down")).given(mailSender).send(any(SimpleMailMessage.class));

        assertThat(mailer.send(failing.inquiryId())).isFalse();
        verify(mailSender, times(InquiryAnswerMailer.MAX_ATTEMPTS)).send(any(SimpleMailMessage.class));
    }
}
