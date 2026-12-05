package edu.myhug.academic;

import jakarta.validation.constraints.*;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class GradeSimulationForm {
    @NotBlank(message = "Chọn học phần.")
    @Pattern(regexp = "[A-Z0-9-]{2,20}", message = "Mã học phần không hợp lệ.")
    private String courseCode;

    @NotNull(message = "Nhập điểm quá trình.")
    @DecimalMin("0")
    @DecimalMax("10")
    @Digits(integer = 2, fraction = 2, message = "Điểm có tối đa 2 chữ số thập phân.")
    private BigDecimal coursework;

    @NotNull(message = "Nhập điểm thi.")
    @DecimalMin("0")
    @DecimalMax("10")
    @Digits(integer = 2, fraction = 2, message = "Điểm có tối đa 2 chữ số thập phân.")
    private BigDecimal exam;

    @NotNull(message = "Nhập tỷ lệ chuyên cần.")
    @DecimalMin("0")
    @DecimalMax("100")
    @Digits(integer = 3, fraction = 2)
    private BigDecimal attendance = new BigDecimal("100");
}
