package com.yo.elderlycarebooking.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "payment")
public record AppPaymentProperties(
                @NotNull Integer qrExpireMinutes,

                @NotNull @Valid VnPayProperties vnpay,

                @NotNull @Valid MoMoProperties momo) {
        public record VnPayProperties(
                        @NotBlank String payUrl, // URL thanh toán
                        @NotBlank String tmnCode, // Mã merchant (mã định danh do VNPay cấp)
                        @NotBlank String hashSecret, // Mật khẩu
                        @NotBlank String returnUrl, // URL nhận kết quả
                        @NotBlank String version, // Phiên bản
                        @NotBlank String command // Lệnh
        ) {
        }

        public record MoMoProperties(
                        @NotBlank String endpoint, // URL thanh toán
                        @NotBlank String partnerCode, // Mã merchant (do MoMo cấp)
                        @NotBlank String accessKey, // API key dùng để xác thực
                        @NotBlank String secretKey, // Secret key dùng để mã hóa dữ liệu
                        @NotBlank String redirectUrl, // URL nhận kết quả
                        @NotBlank String ipnUrl, // URL xử lý IPN
                        @NotBlank String requestType // Loại request
        ) {
        }
}
