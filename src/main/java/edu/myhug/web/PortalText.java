package edu.myhug.web;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

@Component("portalText")
public class PortalText {
    public String provider(String value) {
        return switch (value == null ? "" : value) {
            case "GEMINI" -> t("Google Gemini", "Google Gemini");
            case "GEMINI_ACADEMIC" -> t("Gemini · tra cứu học vụ", "Gemini · academic lookup");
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
