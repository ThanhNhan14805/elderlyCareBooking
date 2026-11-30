package com.yo.elderlycarebooking.common;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class PaymentCryptoUtils {

    private PaymentCryptoUtils() {
    }

    // Ký chữ ký số HMAC-SHA512 (Chuẩn VNPay v2.1.0)
    public static String hmacSHA512(String secretKey, String data) {
        return computeHmac("HmacSHA512", secretKey, data);
    }

    // Ký chữ ký số HMAC-SHA256 (Chuẩn MoMo v2 AIO)
    public static String hmacSHA256(String secretKey, String data) {
        return computeHmac("HmacSHA256", secretKey, data);
    }

    // So sánh chữ ký theo thời gian hằng số (Constant-time) chống Timing Attack
    public static boolean constantTimeEquals(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        return MessageDigest.isEqual(
                // MessageDigest: Tạo mã băm kiểm tra toàn vẹn dữ liệu
                // Dùng khi bạn muốn băm nhanh một chuỗi
                expectedHex.trim().toLowerCase().getBytes(StandardCharsets.UTF_8),
                actualHex.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    // Trích xuất địa chỉ IP thực của Client cho tham số vnp_IpAddr
    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }
        String ipAddress = request.getHeader("X-Forwarded-For");
        // getHeader: lấy địa chỉ IP của người dùng
        // dùng khi server nằm sau proxy hoặc load balancer
        if (ipAddress != null && !ipAddress.isBlank()) {
            return ipAddress.split(",")[0].trim();
        }
        ipAddress = request.getRemoteAddr();
        // getRemoteAddr: lấy địa chỉ IP của người dùng
        // dùng khi server không nằm sau proxy hoặc load balancer
        if ("0:0:0:0:0:0:0:1".equals(ipAddress) || "::1".equals(ipAddress)) {
            return "127.0.0.1";
        }
        return ipAddress != null ? ipAddress : "127.0.0.1";
    }

    private static String computeHmac(String algorithm, String secretKey, String data) {
        try {
            // 1. Lấy cỗ máy băm của Java ("HmacSHA256" cho MoMo, hoặc "HmacSHA512" cho
            // VNPay)
            Mac hmac = Mac.getInstance(algorithm);
            // 2. Bọc chuỗi khóa bí mật (secretKey) thành đối tượng khóa chuẩn UTF-8
            SecretKeySpec secretKeySpec = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), algorithm);
            // 3. Nạp khóa bí mật vào cỗ máy băm
            hmac.init(secretKeySpec);
            // 4. Đưa chuỗi dữ liệu gốc (data) vào băm -> trả ra mảng byte nhị phân
            byte[] bytes = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            // 5. Đổi mảng byte nhị phân sang chuỗi chữ cái hệ 16 (Hex: 0-9, a-f), ví dụ:
            // "a3f901c8..."
            return HexFormat.of().formatHex(bytes);
        } catch (Exception ex) {
            throw new IllegalStateException("Lỗi tạo chữ ký bảo mật " + algorithm, ex);
        }
    }
}
