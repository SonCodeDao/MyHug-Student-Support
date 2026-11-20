package edu.timeless.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class QueueTicketForm {
    @NotBlank(message = "{validation.campus.required}")
    private String campusId;

    @NotBlank(message = "{validation.service.required}")
    private String serviceId;

    @NotBlank(message = "{validation.name.required}")
    @Size(max = 120, message = "{validation.name.max}")
    private String fullName;

    @NotBlank(message = "{validation.studentId.required}")
    @Pattern(regexp = "[A-Za-z0-9_-]{3,30}", message = "{validation.studentId.format}")
    private String studentId;

    @Min(value = 1900, message = "{validation.birthYear.range}")
    @Max(value = 2100, message = "{validation.birthYear.range}")
    private short birthYear;

    @NotBlank(message = "{validation.phone.required}")
    @Pattern(regexp = "0[0-9]{9,10}", message = "{validation.phone.format}")
    private String phone;
}
