package com.yo.elderlycarebooking.dto.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MoMoCreateOrderResponse(
                String partnerCode, // ID của đối tác
                String orderId, // ID đơn hàng do đối tác tạo
                String requestId, // ID yêu cầu
                Long amount, // Số tiền
                Long responseTime, // Thời gian phản hồi
                String message, // Thông báo
                Integer resultCode, // Mã lỗi
                String payUrl, // URL thanh toán
                String deeplink, // URL ứng dụng MoMo
                String qrCodeUrl // Mã QR
) {
}
