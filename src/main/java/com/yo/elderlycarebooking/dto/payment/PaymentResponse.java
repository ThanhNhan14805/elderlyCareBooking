package com.yo.elderlycarebooking.dto.payment;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum;
import com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum;

import java.math.BigDecimal;
import java.sql.Timestamp;

@JsonInclude(JsonInclude.Include.NON_NULL) // để tự động ẩn các trường null
public record PaymentResponse(
                Long paymentId,
                Long bookingId,
                String bookingCode,
                String transactionCode,
                BigDecimal amount,
                PaymentMethodEnum paymentMethod,
                PaymentTransactionStatusEnum status,
                String paymentUrl, // đường dẫn đến trang thanh toán
                Timestamp expiresAt, // thời gian hết hạn thanh toán
                Timestamp paidAt, // thời gian thanh toán
                String gatewayResponse, // response từ gateway thanh toán
                Timestamp createdAt // thời gian tạo
) {
}
