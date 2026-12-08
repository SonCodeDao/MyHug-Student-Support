package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

class StudentEmailNotificationServiceTest {
    @Test
    void sendsCommittedStudentUpdateToRealAddress() {
        AccountRepository accounts = mock(AccountRepository.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> senders = mock(ObjectProvider.class);
        when(senders.getIfAvailable()).thenReturn(sender);
        Account student = new Account();
        student.setAccountId(7L);
        student.setFullName("Nguyễn Minh An");
        student.setRole("STUDENT");
        student.setActive(true);
        student.setEmail("minhan@gmail.com");
        when(accounts.findById(7L)).thenReturn(Optional.of(student));

        StudentEmailNotificationService service =
                new StudentEmailNotificationService(
                        mock(ApplicationEventPublisher.class),
                        accounts,
                        senders,
                        new MockEnvironment()
                                .withProperty("spring.mail.host", "smtp.gmail.com")
                                .withProperty("spring.mail.username", "myhug.sender@gmail.com")
                                .withProperty("spring.mail.password", "configured-secret"));
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "fromAddress", "myhug.sender@gmail.com");
        ReflectionTestUtils.setField(service, "baseUrl", "http://localhost:8080");

        service.sendAfterCommit(
                new StudentEmailNotificationService.StudentEmailNotice(
                        7L, "Yêu cầu đã cập nhật", "Đang được xử lý", "/student/cases/4"));

        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertEquals("minhan@gmail.com", message.getValue().getTo()[0]);
        assertEquals("MyHug · Yêu cầu đã cập nhật", message.getValue().getSubject());
        assertTrue(message.getValue().getText().contains("Đang được xử lý"));
        assertTrue(message.getValue().getText().contains("http://localhost:8080/student/cases/4"));
    }

    @Test
    void doesNotSendToSeededDemoAddress() {
        assertFalse(StudentEmailNotificationService.isSendableAddress("student@myhug.demo"));
    }

    @Test
    void acceptsARealEmailAddress() {
        assertTrue(StudentEmailNotificationService.isSendableAddress("student@gmail.com"));
    }
}
