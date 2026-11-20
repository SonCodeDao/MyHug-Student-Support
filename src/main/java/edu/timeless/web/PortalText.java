package edu.timeless.web;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

@Component("portalText")
public class PortalText {
    public String t(String vi, String en) {
        return "en".equals(LocaleContextHolder.getLocale().getLanguage()) ? en : vi;
    }
    public String status(String value) {
        return switch (value == null ? "" : value) {
            case "DRAFT" -> t("Bản nháp", "Draft");
            case "SUBMITTED" -> t("Đã nộp", "Submitted");
            case "REVIEWING" -> t("Đang kiểm tra", "Under review");
            case "NEEDS_INFO" -> t("Cần bổ sung", "Action required");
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
