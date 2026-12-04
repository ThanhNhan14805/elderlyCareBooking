package com.yo.elderlycarebooking.dto.review;

import java.sql.Timestamp;

public record ReviewResponse(
        Long reviewId,
        Long bookingId,
        String bookingCode,
        Long customerId,
        String customerName,
        Long caregiverId,
        String caregiverName,
        Integer rating,
        String comment,
        Timestamp createdAt
) {
}
