package com.yo.elderlycarebooking.repository;

import com.yo.elderlycarebooking.domain.entity.CareLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CareLogRepository extends JpaRepository<CareLog, Long> {

    @Override
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.recipient", "booking.caregiver", "booking.caregiver.user"})
    Optional<CareLog> findById(Long id);

    // Lấy toàn bộ nhật ký của 1 ca làm việc theo dòng thời gian mới nhất trước
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.recipient", "booking.caregiver", "booking.caregiver.user"})
    List<CareLog> findByBookingIdOrderByRecordedAtDesc(Long bookingId);

    // Xem lịch sử theo dõi sinh hiệu xuyên suốt các ca của 1 Người cao tuổi
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.recipient", "booking.caregiver", "booking.caregiver.user"})
    @Query("""
            SELECT cl FROM CareLog cl
            WHERE cl.booking.recipient.id = :recipientId
            """)
    Page<CareLog> findByRecipientId(
            @Param("recipientId") Long recipientId,
            Pageable pageable
    );

    
    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.recipient", "booking.caregiver", "booking.caregiver.user"})
    @Query("""
            SELECT cl FROM CareLog cl
            JOIN cl.booking b
            JOIN b.recipient rec
            LEFT JOIN b.caregiver cg
            LEFT JOIN cg.user cgu
            WHERE (:bookingId IS NULL OR b.id = :bookingId)
              AND (:recipientId IS NULL OR rec.id = :recipientId)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(b.bookingCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(rec.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(cgu.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(cl.mealsIntake, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(cl.medicationsGiven, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(cl.caregiverNotes, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<CareLog> searchAllCareLogs(
            @Param("bookingId") Long bookingId,
            @Param("recipientId") Long recipientId,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
