package edu.timeless.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TicketLookupForm {
    @NotBlank(message = "{validation.ticketNumber.required}")
    @Size(max = 24, message = "{validation.ticketNumber.invalid}")
    @Pattern(regexp = "(?i)TL-[A-Z0-9-]{1,21}", message = "{validation.ticketNumber.format}")
    private String ticketNumber;

    @NotBlank(message = "{validation.phone.registeredRequired}")
    @Pattern(regexp = "0[0-9]{9,10}", message = "{validation.phone.format}")
    private String phone;
}
