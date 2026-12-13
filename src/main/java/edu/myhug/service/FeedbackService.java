package edu.myhug.service;

import edu.myhug.domain.Conversation;
import edu.myhug.domain.Feedback;
import edu.myhug.domain.Message;
import edu.myhug.domain.Notification;
import edu.myhug.domain.SupportCase;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.ConversationRepository;
import edu.myhug.repository.FeedbackRepository;
import edu.myhug.repository.MessageRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.repository.SupportCaseEventRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FeedbackService {
  private final FeedbackRepository feedbacks;
  private final SupportCaseRepository cases;
  private final AccountRepository accounts;
  private final ConversationRepository conversations;
  private final MessageRepository messages;
  private final NotificationRepository notifications;
  private final SupportCaseEventRepository caseEvents;

  @Transactional(readOnly = true)
  public Feedback existingCaseFeedback(long caseId, SessionUser user) {
    return feedbacks
        .findBySupportCase_CaseIdAndAccount_AccountId(caseId, user.accountId())
        .orElse(null);
  }

  @Transactional
  public Feedback submitCaseFeedback(long caseId, int rating, String comment, SessionUser user) {
    if (rating < 1 || rating > 5)
      throw new IllegalArgumentException("Chọn mức đánh giá từ 1 đến 5 sao.");
    var supportCase =
        cases
            .findForUpdate(caseId)
            .filter(item -> user.accountId().equals(item.getStudent().getAccountId()))
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu của bạn."));
    if (!supportCase.getStatus().equals("RESOLVED") && !supportCase.getStatus().equals("CLOSED")) {
      throw new IllegalArgumentException("Bạn có thể đánh giá sau khi yêu cầu được xử lý xong.");
    }
    if (feedbacks.existsBySupportCase_CaseIdAndAccount_AccountId(caseId, user.accountId())) {
      throw new IllegalArgumentException("Yêu cầu này đã có đánh giá.");
    }
    String normalizedComment = comment == null ? null : comment.trim();
    if (normalizedComment != null && normalizedComment.length() > 500) {
      throw new IllegalArgumentException("Góp ý tối đa 500 ký tự.");
    }
    Feedback feedback = new Feedback();
    feedback.setAccount(accounts.getReferenceById(user.accountId()));
    feedback.setSupportCase(supportCase);
    feedback.setRating((byte) rating);
    feedback.setComment(
        normalizedComment == null || normalizedComment.isBlank() ? null : normalizedComment);
    feedback.setCreatedAt(LocalDateTime.now());
    return feedbacks.save(feedback);
  }

  @Transactional
  public void requestFollowUp(long caseId, String reason, SessionUser user) {
    String detail = reason.strip();
    if (detail.length() < 10 || detail.length() > 500) {
      throw new IllegalArgumentException("Nêu nội dung cần xem lại trong 10–500 ký tự.");
    }
    SupportCase supportCase =
        cases.findForUpdate(caseId)
            .filter(item -> user.accountId().equals(item.getStudent().getAccountId()))
            .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu của bạn."));
    if (!"RESOLVED".equals(supportCase.getStatus())) {
      throw new IllegalArgumentException("Chỉ có thể yêu cầu xem lại khi đã có kết quả.");
    }
    reopenForFollowUp(supportCase, detail);
  }

  private void reopenForFollowUp(SupportCase supportCase, String detail) {
    LocalDateTime now = LocalDateTime.now();
    String previousStatus = supportCase.getStatus();
    if (supportCase.getAssignee() != null && !supportCase.getAssignee().isActive()) {
      supportCase.setAssignee(null);
    }
    String nextStatus = supportCase.getAssignee() == null ? "OPEN" : "IN_PROGRESS";
    supportCase.setStatus(nextStatus);
    supportCase.setClosedAt(null);
    supportCase.setSlaDueAt(now.plusHours(8));
    supportCase.setUpdatedAt(now);
    cases.save(supportCase);
    var event = new edu.myhug.domain.SupportCaseEvent();
    event.setSupportCase(supportCase);
    event.setActor(accounts.getReferenceById(supportCase.getStudent().getAccountId()));
    event.setEventType("STATUS_CHANGED");
    event.setFromStatus(previousStatus);
    event.setToStatus(nextStatus);
    event.setNote("Sinh viên yêu cầu xem lại kết quả.");
    event.setCreatedAt(now);
    caseEvents.save(event);
    Conversation conversation =
        conversations
            .findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(supportCase.getCaseId())
            .orElseGet(
                () -> {
                  Conversation created = new Conversation();
                  created.setStudent(supportCase.getStudent());
                  created.setSupportCase(supportCase);
                  created.setTitle(supportCase.getDisplayNumber() + " · " + supportCase.getSubject());
                  created.setStatus("ESCALATED");
                  created.setCreatedAt(now);
                  created.setUpdatedAt(now);
                  return conversations.save(created);
                });
    Message message = new Message();
    message.setConversation(conversation);
    message.setSenderRole("STUDENT");
    message.setBody(detail);
    message.setCreatedAt(now);
    messages.save(message);
    conversation.setUpdatedAt(now);
    conversations.save(conversation);
    String body =
        "Yêu cầu đã được mở lại để bộ phận hỗ trợ xem xét.";
    notify(
        supportCase,
        supportCase.getStudent(),
        "Đã mở lại yêu cầu " + supportCase.getDisplayNumber(),
        body,
        now);
    if (supportCase.getAssignee() != null) {
      notify(
          supportCase,
          supportCase.getAssignee(),
          "Cần theo dõi lại " + supportCase.getDisplayNumber(),
          "Sinh viên đã gửi nội dung cần xem lại.",
          now);
    } else {
      accounts
          .findFirstByCampus_CampusIdAndRoleAndActiveTrueOrderByCreatedAtAsc(
              supportCase.getCampus().getCampusId(), "STAFF")
          .ifPresent(
              account ->
                  notify(
                      supportCase,
                      account,
                      "Cần theo dõi lại " + supportCase.getDisplayNumber(),
                      body,
                      now));
    }
  }

  private void notify(
      SupportCase supportCase,
      edu.myhug.domain.Account account,
      String title,
      String body,
      LocalDateTime now) {
    Notification notification = new Notification();
    notification.setAccount(account);
    notification.setTitle(title);
    notification.setBody(body);
    notification.setCreatedAt(now);
    notification.setActionUrl(
        "STUDENT".equals(account.getRole())
            ? "/student/cases/" + supportCase.getCaseId()
            : "/staff/cases/" + supportCase.getCaseId());
    notifications.save(notification);
  }
}
