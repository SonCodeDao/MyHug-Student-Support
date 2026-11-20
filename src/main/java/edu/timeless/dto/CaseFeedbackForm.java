package edu.timeless.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CaseFeedbackForm {
    @Min(value = 1, message = "{validation.feedback.ratingMin}")
    @Max(value = 5, message = "{validation.feedback.ratingMax}")
    private int rating;

    @Size(max = 500, message = "{validation.feedback.commentMax}")
    private String comment;
}
