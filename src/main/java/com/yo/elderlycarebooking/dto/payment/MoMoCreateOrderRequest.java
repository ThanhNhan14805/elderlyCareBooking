package com.yo.elderlycarebooking.dto.payment;

public record MoMoCreateOrderRequest(
        String partnerCode, // ID của đối tác 
        String requestId, // 
        long amount, 
        String orderId,
        String orderInfo,
        String redirectUrl, // chuyển hướng URL
        String ipnUrl, // Thông báo giao dịch
        String requestType, 
        String extraData, 
        Integer orderExpireTime, 
        String lang, // en | vi
        String signature ) {
}
