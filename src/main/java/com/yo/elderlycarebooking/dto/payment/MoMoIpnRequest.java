package com.yo.elderlycarebooking.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MoMoIpnRequest(
        @NotBlank String partnerCode, // mã đối tác
        @NotBlank String orderId,
        @NotBlank String requestId,
        @NotNull Long amount, // số tiền
        String orderInfo,
        String orderType,
        @NotNull Long transId,
        @NotNull Integer resultCode,
        String message,
        String payType,
        @NotNull Long responseTime,
        String extraData,
        @NotBlank String signature
) {
}
