package com.yo.elderlycarebooking.dto.payment;

import com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum;
import jakarta.validation.constraints.NotNull;

public record PaymentRequest(
        @NotNull(message = "Mã đơn đặt lịch (bookingId) không được để trống")
        Long bookingId,

        @NotNull(message = "Phương thức thanh toán không được để trống (CASH, MOMO, VNPAY, CREDIT_CARD)")
        PaymentMethodEnum paymentMethod
) {
}
