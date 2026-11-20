package edu.timeless.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupportCaseForm {
    @NotBlank(message = "{validation.support.serviceRequired}")
    private String serviceId;

    @NotBlank(message = "{validation.support.campusRequired}")
    private String campusId;

    @NotBlank(message = "{validation.support.subjectRequired}")
    @Size(max = 180, message = "{validation.support.subjectMax}")
    private String subject;

    @NotBlank(message = "{validation.support.summaryRequired}")
    @Size(min = 10, max = 1200, message = "{validation.support.summarySize}")
    private String summary;

    private Long conversationId;
}
