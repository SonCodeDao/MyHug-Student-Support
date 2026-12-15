package edu.myhug.web;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

@Component("portalText")
public class PortalText {
  public String provider(String value) {
    return switch (value == null ? "" : value) {
      case "GEMINI" -> t("Google Gemini", "Google Gemini");
      case "GEMINI_ACADEMIC" -> t("Gemini · tra cứu hỗ trợ", "Gemini · support lookup");
      case "ACADEMIC" -> t("Học vụ MyHug · chỉ đọc", "MyHug academics · read only");
      case "POLICY" -> t("Phạm vi trợ lý MyHug", "MyHug assistant scope");
      default -> t("Hướng dẫn MyHug", "MyHug guidance");
    };
  }

  public String t(String vi, String en) {
    return "en".equals(LocaleContextHolder.getLocale().getLanguage()) ? en : vi;
  }

  public String status(String value) {
    return switch (value == null ? "" : value) {
      case "DRAFT" -> t("Bản nháp", "Draft");
      case "SUBMITTED" -> t("Đã nộp", "Submitted");
      case "RECEIVED" -> t("Đã tiếp nhận", "Received");
      case "ASSIGNED" -> t("Đã phân công", "Assigned");
      case "TRANSFERRED" -> t("Đã chuyển giao", "Transferred");
      case "DEPT_REQUESTED" -> t("Đề nghị chuyển phòng", "Department transfer requested");
      case "DEPT_ACCEPTED" -> t("Phòng mới đã nhận", "Department accepted");
      case "DEPT_RETURNED" -> t("Đã hủy chuyển phòng", "Department transfer cancelled");
      case "REVIEWER_RECOVERED" -> t("Đã phân công lại người duyệt", "Reviewer reassigned");
      case "RECUSED" -> t("Đã thay người duyệt", "Reviewer changed");
      case "CORRECTION_REQUESTED" -> t("Yêu cầu đính chính", "Correction requested");
      case "CORRECTION_PUBLISHED" -> t("Đã phát hành đính chính", "Correction published");
      case "CORRECTION_DECLINED" -> t("Từ chối đính chính", "Correction declined");
      case "RESULT_PREVIOUS" -> t("Nội dung trước đính chính", "Previous result");
      case "DELIVER_RESULT" -> t("Đã trả kết quả", "Result issued");
      case "REFER" -> t("Xin ý kiến cấp trên", "Senior review requested");
      case "RESULT_FILE" -> t("Tệp kết quả", "Result file");
      case "REVIEWING" -> t("Đang kiểm tra", "Under review");
      case "NEEDS_INFO" -> t("Cần bổ sung", "Action required");
      case "RESUBMITTED" -> t("Đã nộp bổ sung", "Resubmitted");
      case "APPROVAL_PENDING" -> t("Chờ duyệt", "Awaiting approval");
      case "APPROVED" -> t("Đã duyệt", "Approved");
      case "REJECTED" -> t("Từ chối", "Rejected");
      case "CANCELLED" -> t("Đã hủy", "Cancelled");
      case "BOOKED" -> t("Đã xác nhận", "Confirmed");
      case "COMPLETED" -> t("Đã hoàn tất", "Completed");
      case "NO_SHOW" -> t("Vắng mặt", "No show");
      case "NOTE" -> t("Ghi chú nội bộ", "Internal note");
      case "UPLOAD" -> t("Bổ sung tài liệu", "Document uploaded");
      default -> value;
    };
  }
}
