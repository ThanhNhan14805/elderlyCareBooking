package com.yo.elderlycarebooking.mapper;

import com.yo.elderlycarebooking.domain.entity.Payment;
import com.yo.elderlycarebooking.dto.payment.PaymentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.sql.Timestamp;
import java.util.List;

@Mapper(componentModel = "spring")
public interface PaymentMapper {

    @Mapping(source = "id", target = "paymentId")
    @Mapping(source = "booking.id", target = "bookingId")
    @Mapping(source = "booking.bookingCode", target = "bookingCode")
    @Mapping(target = "paymentUrl", ignore = true)
    @Mapping(target = "expiresAt", ignore = true)
    PaymentResponse toResponse(Payment payment);

    List<PaymentResponse> toResponseList(List<Payment> payments);

    @Mapping(source = "payment.id", target = "paymentId")
    @Mapping(source = "payment.booking.id", target = "bookingId")
    @Mapping(source = "payment.booking.bookingCode", target = "bookingCode")
    @Mapping(source = "paymentUrl", target = "paymentUrl")
    @Mapping(source = "expiresAt", target = "expiresAt")
    PaymentResponse toInitResponse(Payment payment, String paymentUrl, Timestamp expiresAt);
}
