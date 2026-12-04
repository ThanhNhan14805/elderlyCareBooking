package com.yo.elderlycarebooking.controller;

import com.yo.elderlycarebooking.common.ApiResponse;
import com.yo.elderlycarebooking.dto.review.ReviewRequest;
import com.yo.elderlycarebooking.dto.review.ReviewResponse;
import com.yo.elderlycarebooking.dto.review.ReviewUpdateRequest;
import com.yo.elderlycarebooking.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<ReviewResponse> createReview(
            Authentication authentication,
            @Valid @RequestBody ReviewRequest request
    ) {
        return ApiResponse.success(
                "Gửi đánh giá ca làm thành công",
                reviewService.createReview(authentication.getName(), request)
        );
    }

    @GetMapping("/caregiver/{caregiverId}")
    public ApiResponse<Page<ReviewResponse>> getReviewsByCaregiver(
            @PathVariable Long caregiverId,
            @RequestParam(required = false) Integer rating,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy danh sách đánh giá của chăm sóc viên thành công",
                reviewService.getReviewsByCaregiver(caregiverId, rating, pageable)
        );
    }

    @GetMapping("/booking/{bookingId}")
    public ApiResponse<ReviewResponse> getReviewByBookingId(
            @PathVariable Long bookingId,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy thông tin đánh giá theo đơn đặt lịch thành công",
                reviewService.getReviewByBookingId(bookingId, authentication.getName())
        );
    }

    // Khách hàng xem lại danh sách các đánh giá mình đã viết
    @GetMapping("/my")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<Page<ReviewResponse>> getMyReviews(
            Authentication authentication,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy danh sách đánh giá của bạn thành công",
                reviewService.getMyReviews(authentication.getName(), pageable)
        );
    }

    // Khách hàng chỉnh sửa đánh giá của mình & đồng bộ lại avgRating
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<ReviewResponse> updateReview(
            @PathVariable Long id,
            Authentication authentication,
            @Valid @RequestBody ReviewUpdateRequest request
    ) {
        return ApiResponse.success(
                "Cập nhật đánh giá thành công",
                reviewService.updateReview(id, authentication.getName(), request)
        );
    }

    //  Xoá đánh giá (Chủ đánh giá hoặc Admin kiểm duyệt) & đồng bộ lại avgRating
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<Void> deleteReview(
            @PathVariable Long id,
            Authentication authentication
    ) {
        reviewService.deleteReview(id, authentication.getName());
        return ApiResponse.success("Xoá đánh giá thành công", null);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Page<ReviewResponse>> getAllReviewsForAdmin(
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) Long caregiverId,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy toàn bộ danh sách đánh giá thành công",
                reviewService.getAllReviewsForAdmin(rating, caregiverId, keyword, pageable)
        );
    }
}
