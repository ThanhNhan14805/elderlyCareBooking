package com.yo.elderlycarebooking.repository;

import com.yo.elderlycarebooking.domain.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;


import java.util.Optional;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    @Override
    @EntityGraph(attributePaths = {"booking", "customer", "caregiver", "caregiver.user"})
    Optional<Review> findById(Long id);

    boolean existsByBookingId(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "customer", "caregiver", "caregiver.user"})
    Optional<Review> findByBookingId(Long bookingId);

    //  Xem danh sách đánh giá của 1 Caregiver (lọc theo số sao nếu có)
    @EntityGraph(attributePaths = {"booking", "customer", "caregiver", "caregiver.user"})
    @Query("""
            SELECT r FROM Review r
            WHERE r.caregiver.id = :caregiverId
              AND (:rating IS NULL OR r.rating = :rating)
            """)
    Page<Review> findByCaregiverIdAndOptionalRating(
            @Param("caregiverId") Long caregiverId,
            @Param("rating") Integer rating,
            Pageable pageable
    );

    //  Khách hàng xem lại danh sách các đánh giá mình đã viết
    @EntityGraph(attributePaths = {"booking", "customer", "caregiver", "caregiver.user"})
    @Query("""
            SELECT r FROM Review r
            WHERE r.customer.username = :username
            """)
    Page<Review> findMyReviews(
            @Param("username") String username,
            Pageable pageable
    );

    //  Admin tìm kiếm & lọc toàn bộ đánh giá trên hệ thống
    @EntityGraph(attributePaths = {"booking", "customer", "caregiver", "caregiver.user"})
    @Query("""
            SELECT r FROM Review r
            JOIN r.customer cu
            JOIN r.caregiver cg
            JOIN cg.user cgu
            JOIN r.booking b
            WHERE (:rating IS NULL OR r.rating = :rating)
              AND (:caregiverId IS NULL OR cg.id = :caregiverId)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(COALESCE(r.comment, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(cu.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(cgu.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(b.bookingCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<Review> searchAllReviews(
            @Param("rating") Integer rating,
            @Param("caregiverId") Long caregiverId,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    //  Tính trung bình điểm số sao thực tế của Caregiver trực tiếp trên Database
    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.caregiver.id = :caregiverId")
    Double calculateAverageRating(@Param("caregiverId") Long caregiverId);
}
