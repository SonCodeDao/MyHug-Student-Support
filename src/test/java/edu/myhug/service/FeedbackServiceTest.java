package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

class FeedbackServiceTest {
    @Test
    void lowRatingReopensResolvedCaseAndNotifiesOwner() {
        var f = new Fixture();
        var feedback = f.service.submitCaseFeedback(10L, 2, "Chưa giải quyết xong", f.studentUser);

        assertNotNull(feedback);
        assertEquals("IN_PROGRESS", f.supportCase.getStatus());
        assertNull(f.supportCase.getClosedAt());
        verify(f.cases).save(f.supportCase);
        verify(f.messages)
                .save(
                        argThat(
                                m ->
                                        "SYSTEM".equals(m.getSenderRole())
                                                && m.getBody().contains("mở lại")));
        verify(f.caseEvents)
                .save(
                        argThat(
                                event ->
                                        "STATUS_CHANGED".equals(event.getEventType())
                                                && "RESOLVED".equals(event.getFromStatus())
                                                && "IN_PROGRESS".equals(event.getToStatus())));
        verify(f.notifications, times(2)).save(any(Notification.class));
    }

    @Test
    void satisfactoryRatingKeepsCaseResolved() {
        var f = new Fixture();
        f.service.submitCaseFeedback(10L, 5, "Đã ổn", f.studentUser);

        assertEquals("RESOLVED", f.supportCase.getStatus());
        verify(f.cases, never()).save(any(SupportCase.class));
        verifyNoInteractions(f.messages, f.notifications, f.caseEvents);
    }

    private static class Fixture {
        final FeedbackRepository feedbacks = mock(FeedbackRepository.class);
        final SupportCaseRepository cases = mock(SupportCaseRepository.class);
        final AccountRepository accounts = mock(AccountRepository.class);
        final ConversationRepository conversations = mock(ConversationRepository.class);
        final MessageRepository messages = mock(MessageRepository.class);
        final NotificationRepository notifications = mock(NotificationRepository.class);
        final SupportCaseEventRepository caseEvents = mock(SupportCaseEventRepository.class);
        final FeedbackService service =
                new FeedbackService(
                        feedbacks,
                        cases,
                        accounts,
                        conversations,
                        messages,
                        notifications,
                        caseEvents);
        final Account student = new Account();
        final Account assigned = new Account();
        final SupportCase supportCase = new SupportCase();
        final Conversation conversation = new Conversation();
        final SessionUser studentUser =
                new SessionUser(1L, "student", "Demo Student", "STUDENT", "cs1");

        Fixture() {
            student.setAccountId(1L);
            student.setFullName("Demo Student");
            assigned.setAccountId(2L);
            assigned.setFullName("Assigned Staff");
            supportCase.setCaseId(10L);
            supportCase.setCaseNumber("MH-CASE-001");
            supportCase.setStudent(student);
            supportCase.setAssignee(assigned);
            supportCase.setStatus("RESOLVED");
            supportCase.setClosedAt(LocalDateTime.now());
            conversation.setConversationId(20L);
            conversation.setStudent(student);
            conversation.setSupportCase(supportCase);
            when(cases.findByCaseIdAndStudent_AccountId(10L, 1L))
                    .thenReturn(Optional.of(supportCase));
            when(feedbacks.existsBySupportCase_CaseIdAndAccount_AccountId(10L, 1L))
                    .thenReturn(false);
            when(feedbacks.save(any(Feedback.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(conversations.findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(10L))
                    .thenReturn(Optional.of(conversation));
            when(accounts.getReferenceById(1L)).thenReturn(student);
            when(accounts.getReferenceById(2L)).thenReturn(assigned);
        }
    }
}
