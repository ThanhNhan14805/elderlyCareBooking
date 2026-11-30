package com.yo.elderlycarebooking.controller;

import com.yo.elderlycarebooking.common.ApiResponse;
import com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum;
import com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum;
import com.yo.elderlycarebooking.dto.payment.MoMoIpnRequest;
import com.yo.elderlycarebooking.dto.payment.PaymentRequest;
import com.yo.elderlycarebooking.dto.payment.PaymentResponse;
import com.yo.elderlycarebooking.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    // Khách hàng khởi tạo giao dịch thanh toán (VNPAY v2.1.0 / MOMO v2 / CREDIT_CARD / CASH)
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<PaymentResponse> initiatePayment(
            Authentication authentication,
            @Valid @RequestBody PaymentRequest request,
            HttpServletRequest servletRequest
    ) {
        return ApiResponse.success(
                "Khởi tạo giao dịch thanh toán thành công",
                paymentService.initiatePayment(authentication.getName(), request, servletRequest)
        );
    }

    // Trình duyệt người dùng chuyển hướng về sau khi thanh toán trên cổng VNPay (chỉ đọc & verify HMAC-SHA512)
    @GetMapping("/vnpay-return")
    public ApiResponse<Void> vnPayReturn(@RequestParam Map<String, String> params) {
        return ApiResponse.successMessage(paymentService.handleVnPayReturn(params));
    }


    // Server VNPay gọi ngầm (IPN) để xác nhận và cập nhật trạng thái thanh toán chính thức
    // (Trả về đúng cấu trúc JSON RspCode/Message theo tài liệu đặc tả VNPay v2.1.0)
    @GetMapping("/vnpay-ipn")
    public Map<String, String> vnPayIpn(@RequestParam Map<String, String> params) {
        return paymentService.handleVnPayIpn(params);
    }

    // Trình duyệt người dùng chuyển hướng về sau khi thanh toán trên cổng MoMo (chỉ đọc & verify HMAC-SHA256)
    @GetMapping("/momo-return")
    public ApiResponse<Void> momoReturn(@RequestParam Map<String, String> params) {
        return ApiResponse.successMessage(paymentService.handleMoMoReturn(params));
    }


    // Server MoMo gọi ngầm (IPN JSON) để xác nhận và cập nhật trạng thái thanh toán chính thức
    @PostMapping("/momo-ipn")
    public ApiResponse<PaymentResponse> momoIpn(@Valid @RequestBody MoMoIpnRequest ipnRequest) {
        return ApiResponse.success(
                "Xử lý phản hồi MoMo IPN thành công",
                paymentService.handleMoMoIpn(ipnRequest)
        );
    }


    @GetMapping("/my")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<Page<PaymentResponse>> getMyPayments(
            Authentication authentication,
            @RequestParam(required = false) PaymentTransactionStatusEnum status,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy lịch sử giao dịch của bạn thành công",
                paymentService.getMyPayments(authentication.getName(), status, pageable)
        );
    }


    // Xem lịch sử giao dịch của 1 đơn đặt lịch cụ thể
    @GetMapping("/booking/{bookingId}")
    public ApiResponse<List<PaymentResponse>> getPaymentsByBookingId(
            @PathVariable Long bookingId,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy lịch sử giao dịch theo đơn thành công",
                paymentService.getPaymentsByBookingId(bookingId, authentication.getName())
        );
    }

    // Admin đối soát toàn bộ lịch sử giao dịch trên hệ thống
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Page<PaymentResponse>> getAllPaymentsForAdmin(
            @RequestParam(required = false) PaymentTransactionStatusEnum status,
            @RequestParam(required = false) PaymentMethodEnum paymentMethod,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy toàn bộ lịch sử giao dịch thành công",
                paymentService.getAllPaymentsForAdmin(status, paymentMethod, keyword, pageable)
        );
    }
}

