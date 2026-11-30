package com.yo.elderlycarebooking.service;

import com.yo.elderlycarebooking.domain.entity.Booking;
import com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum;
import com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum;
import com.yo.elderlycarebooking.dto.payment.MoMoIpnRequest;
import com.yo.elderlycarebooking.dto.payment.PaymentRequest;
import com.yo.elderlycarebooking.dto.payment.PaymentResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

public interface PaymentService {

    PaymentResponse initiatePayment(String username, PaymentRequest request, HttpServletRequest servletRequest);

    String handleVnPayReturn(Map<String, String> params);

    Map<String, String> handleVnPayIpn(Map<String, String> params);

    String handleMoMoReturn(Map<String, String> params);

    PaymentResponse handleMoMoIpn(MoMoIpnRequest ipnRequest);

    List<PaymentResponse> getPaymentsByBookingId(Long bookingId, String username);

    Page<PaymentResponse> getMyPayments(String username, PaymentTransactionStatusEnum status, Pageable pageable);

    Page<PaymentResponse> getAllPaymentsForAdmin(
            PaymentTransactionStatusEnum status,
            PaymentMethodEnum paymentMethod,
            String keyword,
            Pageable pageable
    );

    void completePendingCashPaymentsOnCheckout(Booking booking);

    void handleBookingCancellation(Booking booking);
}
