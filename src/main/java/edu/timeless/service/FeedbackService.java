package edu.timeless.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import edu.timeless.domain.Feedback;
import edu.timeless.repository.AccountRepository;
import edu.timeless.repository.FeedbackRepository;
import edu.timeless.repository.SupportCaseRepository;
import edu.timeless.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FeedbackService {
    private final FeedbackRepository feedbacks;
    private final SupportCaseRepository cases;
    private final AccountRepository accounts;

    @Transactional(readOnly = true)
    public Feedback existingCaseFeedback(long caseId, SessionUser user) {
        return feedbacks.findBySupportCase_CaseIdAndAccount_AccountId(caseId, user.accountId()).orElse(null);
    }

    @Transactional
    public Feedback submitCaseFeedback(long caseId, int rating, String comment, SessionUser user) {
        if (rating < 1 || rating > 5) throw new IllegalArgumentException("Chọn mức đánh giá từ 1 đến 5 sao.");
        var supportCase = cases.findByCaseIdAndStudent_AccountId(caseId, user.accountId())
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
        feedback.setComment(normalizedComment == null || normalizedComment.isBlank() ? null : normalizedComment);
        feedback.setCreatedAt(LocalDateTime.now());
        return feedbacks.save(feedback);
    }
}
