package com.yo.elderlycarebooking.repository;

import com.yo.elderlycarebooking.domain.entity.Payment;
import com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum;
import com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"booking"})
    @Query("SELECT p FROM Payment p WHERE p.transactionCode = :transactionCode")
    Optional<Payment> findByTransactionCodeForUpdate(@Param("transactionCode") String transactionCode);

    @EntityGraph(attributePaths = {"booking"})
    List<Payment> findAllByBookingIdOrderByCreatedAtDesc(Long bookingId);

    @EntityGraph(attributePaths = {"booking"})
    @Query("""
            SELECT p FROM Payment p
            WHERE p.booking.customer.username = :username
              AND (:status IS NULL OR p.status = :status)
            """)
    Page<Payment> findMyPayments(
            @Param("username") String username,
            @Param("status") PaymentTransactionStatusEnum status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"booking"})
    @Query("""
            SELECT p FROM Payment p
            JOIN p.booking b
            WHERE (:status IS NULL OR p.status = :status)
              AND (:paymentMethod IS NULL OR p.paymentMethod = :paymentMethod)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(COALESCE(p.transactionCode, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.bookingCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<Payment> searchAllPayments(
            @Param("status") PaymentTransactionStatusEnum status,
            @Param("paymentMethod") PaymentMethodEnum paymentMethod,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    // Tự động chuyển các giao dịch quét QR (khác CASH) đang PENDING quá 15 phút sang FAILED
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Payment p
            SET p.status = com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum.FAILED,
                p.gatewayResponse = '{"message":"QR payment expired after 15 minutes"}'
            WHERE p.status = com.yo.elderlycarebooking.domain.enumm.PaymentTransactionStatusEnum.PENDING
              AND p.paymentMethod <> com.yo.elderlycarebooking.domain.enumm.PaymentMethodEnum.CASH
              AND p.createdAt < :cutoffTime
            """)
    int expireOverdueQrPayments(@Param("cutoffTime") Timestamp cutoffTime);
}
