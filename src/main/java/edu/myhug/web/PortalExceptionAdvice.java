package edu.myhug.web;

import edu.myhug.controller.StaffPortalController;
import edu.myhug.controller.StudentPortalController;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice(assignableTypes = {StudentPortalController.class, StaffPortalController.class})
@RequiredArgsConstructor
public class PortalExceptionAdvice {
    private final PortalText text;

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public String staleUpdate(HttpServletRequest request, RedirectAttributes flash) {
        flash.addFlashAttribute(
                "error",
                text.t(
                        "Thông tin vừa được cập nhật ở phiên khác. Tải lại rồi thử lại.",
                        "This record was updated in another session. Reload and try again."));
        return destination(request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String largeUpload(HttpServletRequest request, RedirectAttributes flash) {
        flash.addFlashAttribute(
                "error",
                text.t(
                        "Tệp quá lớn. Mỗi tài liệu tối đa 5 MB.",
                        "File too large. Each document is limited to 5 MB."));
        return destination(request);
    }

    private String destination(HttpServletRequest request) {
        var user = AuthInterceptor.current(request);
        if (user != null && user.hasRole("ADMIN")) return "redirect:/admin/workspace";
        if (user != null && !user.hasRole("STUDENT")) return "redirect:/staff/workspace";
        return "redirect:/student/applications";
    }
}
