package edu.myhug.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import edu.myhug.domain.Account;
import edu.myhug.domain.Message;
import edu.myhug.domain.SupportCase;
import edu.myhug.service.MessageAttachmentService;
import edu.myhug.service.SupportCaseService;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

class SupportChatControllerTest {
    @Test
    void updatesReturnOnlyNewMessagesAndTheirAttachmentsForTheAuthenticatedStudent() {
        SupportCaseService supportCases = mock(SupportCaseService.class);
        MessageAttachmentService attachments = mock(MessageAttachmentService.class);
        var controller = new SupportChatController(supportCases, attachments);
        var student = new SessionUser(7L, "demo.student", "Nguyễn Minh An", "STUDENT", "cs1");
        var studentAccount = new Account();
        studentAccount.setFullName(student.fullName());
        var assigned = new Account();
        assigned.setFullName("Trần Hoàng Nam");
        var supportCase = new SupportCase();
        supportCase.setStudent(studentAccount);
        supportCase.setAssignee(assigned);

        var oldMessage = message(20L, "STAFF", "Cũ");
        var newMessage = message(21L, "STAFF", "Mình đã nhận được hồ sơ.");
        when(supportCases.threadForStudent(5L, student))
                .thenReturn(
                        new SupportCaseService.CaseThread(
                                supportCase, List.of(oldMessage, newMessage)));
        var file =
                new MessageAttachmentService.AttachmentView(
                        33L, "xac-nhan.pdf", "application/pdf", 1024L);
        when(attachments.summaries(List.of(newMessage))).thenReturn(Map.of(21L, List.of(file)));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession(true).setAttribute("myhugUser", student);
        var result = controller.updates(5L, 20L, request);

        assertEquals(HttpStatus.OK, result.getStatusCode());
        assertEquals(1, result.getBody().messages().size());
        var received = result.getBody().messages().get(0);
        assertEquals(21L, received.messageId());
        assertEquals("STAFF", received.senderRole());
        assertEquals("Trần Hoàng Nam", received.senderName());
        assertEquals("Mình đã nhận được hồ sơ.", received.body());
        assertEquals("xac-nhan.pdf", received.attachments().get(0).fileName());
    }

    private Message message(long id, String role, String body) {
        var message = new Message();
        message.setMessageId(id);
        message.setSenderRole(role);
        message.setBody(body);
        message.setCreatedAt(LocalDateTime.of(2026, 12, 3, 18, 48));
        return message;
    }
}
