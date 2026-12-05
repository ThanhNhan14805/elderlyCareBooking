package com.yo.elderlycarebooking.dto.careLog;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CareLogRequest(
        @NotNull(message = "bookingId không được để trống")
        Long bookingId,

        @Min(value = 50, message = "Huyết áp tâm thu tối thiểu là 50 mmHg")
        @Max(value = 260, message = "Huyết áp tâm thu tối đa là 260 mmHg")
        Integer bloodPressureSys,

        @Min(value = 30, message = "Huyết áp tâm trương tối thiểu là 30 mmHg")
        @Max(value = 160, message = "Huyết áp tâm trương tối đa là 160 mmHg")
        Integer bloodPressureDia,

        @Min(value = 30, message = "Nhịp tim tối thiểu là 30 bpm")
        @Max(value = 220, message = "Nhịp tim tối đa là 220 bpm")
        Integer heartRate,

        @DecimalMin(value = "34.0", message = "Thân nhiệt tối thiểu là 34.0°C")
        @DecimalMax(value = "43.0", message = "Thân nhiệt tối đa là 43.0°C")
        @Digits(integer = 2, fraction = 1, message = "Thân nhiệt chỉ chấp nhận tối đa 1 chữ số thập phân (VD: 36.8)")
        BigDecimal temperature,

        @Size(max = 50, message = "Thông tin bữa ăn không được vượt quá 50 ký tự")
        String mealsIntake,

        @Size(max = 2000, message = "Thông tin thuốc đã dùng không được vượt quá 2000 ký tự")
        String medicationsGiven,

        @Size(max = 2000, message = "Ghi chú chăm sóc không được vượt quá 2000 ký tự")
        String caregiverNotes
) {
}
