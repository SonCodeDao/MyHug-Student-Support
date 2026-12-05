package edu.myhug.controller;

import edu.myhug.service.MessageAttachmentService;
import edu.myhug.web.AuthInterceptor;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import java.nio.charset.StandardCharsets;

@Controller
@RequiredArgsConstructor
public class MessageAttachmentController {
    private final MessageAttachmentService attachments;

    @GetMapping({
        "/student/messages/attachments/{id}",
        "/staff/messages/attachments/{id}",
        "/admin/messages/attachments/{id}"
    })
    @ResponseBody
    public ResponseEntity<byte[]> download(@PathVariable long id, HttpServletRequest request) {
        try {
            var file = attachments.download(id, AuthInterceptor.current(request));
            MediaType type = MediaType.parseMediaType(file.contentType());
            return ResponseEntity.ok()
                    .contentType(type)
                    .cacheControl(CacheControl.noStore())
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename(file.fileName(), StandardCharsets.UTF_8)
                                    .build()
                                    .toString())
                    .body(file.content());
        } catch (IllegalArgumentException error) {
            return ResponseEntity.notFound().build();
        }
    }
}
