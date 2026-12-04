package com.yo.elderlycarebooking.service;

import com.yo.elderlycarebooking.dto.review.ReviewRequest;
import com.yo.elderlycarebooking.dto.review.ReviewResponse;
import com.yo.elderlycarebooking.dto.review.ReviewUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReviewService {
    ReviewResponse createReview(String username, ReviewRequest request);

    Page<ReviewResponse> getReviewsByCaregiver(Long caregiverId, Integer rating, Pageable pageable);

    ReviewResponse getReviewByBookingId(Long bookingId, String username);

    Page<ReviewResponse> getMyReviews(String username, Pageable pageable);

    ReviewResponse updateReview(Long reviewId, String username, ReviewUpdateRequest request);

    void deleteReview(Long reviewId, String username);

    Page<ReviewResponse> getAllReviewsForAdmin(Integer rating, Long caregiverId, String keyword, Pageable pageable);
}
