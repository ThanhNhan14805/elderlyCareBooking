package com.yo.elderlycarebooking.service.Impl;

import com.yo.elderlycarebooking.common.exception.BadRequestException;
import com.yo.elderlycarebooking.common.exception.ConflictException;
import com.yo.elderlycarebooking.common.exception.NotFoundException;
import com.yo.elderlycarebooking.domain.entity.Booking;
import com.yo.elderlycarebooking.domain.entity.Caregiver;
import com.yo.elderlycarebooking.domain.entity.Review;
import com.yo.elderlycarebooking.domain.entity.User;
import com.yo.elderlycarebooking.domain.enumm.StatusBookingEnum;
import com.yo.elderlycarebooking.domain.enumm.UserEnum;
import com.yo.elderlycarebooking.dto.review.ReviewRequest;
import com.yo.elderlycarebooking.dto.review.ReviewResponse;
import com.yo.elderlycarebooking.dto.review.ReviewUpdateRequest;
import com.yo.elderlycarebooking.mapper.ReviewMapper;
import com.yo.elderlycarebooking.repository.BookingRepository;
import com.yo.elderlycarebooking.repository.CaregiverRepository;
import com.yo.elderlycarebooking.repository.ReviewRepository;
import com.yo.elderlycarebooking.repository.auth.AuthUserRepository;
import com.yo.elderlycarebooking.service.ReviewService;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@AllArgsConstructor
public class ReviewServiceImpl implements ReviewService {

    private static final BigDecimal DEFAULT_RATING = new BigDecimal("5.00");

    private final AuthUserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final CaregiverRepository caregiverRepository;
    private final ReviewMapper reviewMapper;

    @Override
    @Transactional
    public ReviewResponse createReview(String username, ReviewRequest request) {
        User customer = findUserOrThrow(username);

        Booking booking = bookingRepository.findById(request.bookingId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn đặt lịch với ID: " + request.bookingId()));

        if (!booking.getCustomer().getId().equals(customer.getId())) {
            throw new AccessDeniedException("Bạn chỉ có thể đánh giá đơn đặt lịch thuộc tài khoản của mình");
        }

        if (booking.getStatus() != StatusBookingEnum.COMPLETED) {
            throw new BadRequestException("Chỉ có thể gửi đánh giá khi đơn đặt lịch đã hoàn thành (COMPLETED)");
        }

        if (booking.getCaregiver() == null) {
            throw new BadRequestException("Đơn đặt lịch chưa có chăm sóc viên nên không thể đánh giá");
        }

        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new ConflictException("Đơn đặt lịch này đã được đánh giá");
        }

        // Khóa bản ghi Caregiver (PESSIMISTIC_WRITE) để tránh race condition khi nhiều khách đánh giá cùng lúc
        Caregiver lockedCaregiver = lockCaregiverOrThrow(booking.getCaregiver().getId());

        Review review = reviewMapper.toEntity(request);
        review.setComment(normalizeComment(request.comment()));
        review.setBooking(booking);
        review.setCustomer(customer);
        review.setCaregiver(booking.getCaregiver());

        Review savedReview = reviewRepository.saveAndFlush(review);
        recalculateAndSyncAverageRating(lockedCaregiver);

        return reviewMapper.toResponse(savedReview);
    }


    //  Xem danh sách đánh giá của 1 Caregiver (lọc theo số sao nếu có)
    @Override
    @Transactional(readOnly = true)
    public Page<ReviewResponse> getReviewsByCaregiver(Long caregiverId, Integer rating, Pageable pageable) {
        if (!caregiverRepository.existsById(caregiverId)) {
            throw new NotFoundException("Không tìm thấy hồ sơ chăm sóc viên với ID: " + caregiverId);
        }

        validateOptionalRating(rating);

        return reviewRepository.findByCaregiverIdAndOptionalRating(caregiverId, rating, pageable)
                .map(reviewMapper::toResponse);
    }


    //  Khách hàng xem lại danh sách các đánh giá mình đã viết
    @Override
    @Transactional(readOnly = true)
    public ReviewResponse getReviewByBookingId(Long bookingId, String username) {
        User currentUser = findUserOrThrow(username);

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn đặt lịch với ID: " + bookingId));

        boolean isAssignedCaregiver = booking.getCaregiver() != null
                && booking.getCaregiver().getUser().getId().equals(currentUser.getId());

        if (currentUser.getRole() != UserEnum.ADMIN && !booking.getCustomer().getId().equals(currentUser.getId()) && !isAssignedCaregiver) {
            throw new AccessDeniedException("Bạn không có quyền xem đánh giá của đơn đặt lịch này");
        }

        Review review = reviewRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new NotFoundException("Đơn đặt lịch này chưa có đánh giá"));

        return reviewMapper.toResponse(review);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewResponse> getMyReviews(String username, Pageable pageable) {
        return reviewRepository.findMyReviews(username, pageable)
                .map(reviewMapper::toResponse);
    }

    @Override
    @Transactional
    public ReviewResponse updateReview(Long reviewId, String username, ReviewUpdateRequest request) {
        User customer = findUserOrThrow(username);
        Review review = findReviewOrThrow(reviewId);

        if (!review.getCustomer().getId().equals(customer.getId())) {
            throw new AccessDeniedException("Bạn chỉ có thể chỉnh sửa đánh giá do chính mình tạo");
        }

        Caregiver lockedCaregiver = lockCaregiverOrThrow(review.getCaregiver().getId());

        reviewMapper.updateEntityFromRequest(request, review);
        review.setComment(normalizeComment(request.comment()));

        //saveAndFlush: có tác dụng ép Hibernate bắn câu lệnh SQL INSERT / UPDATE xuống thẳng PostgreSQL ngay lập tức tại dòng code đó
        Review updatedReview = reviewRepository.saveAndFlush(review);
        recalculateAndSyncAverageRating(lockedCaregiver);

        return reviewMapper.toResponse(updatedReview);
    }

    @Override
    @Transactional
    public void deleteReview(Long reviewId, String username) {
        User currentUser = findUserOrThrow(username);
        Review review = findReviewOrThrow(reviewId);

        if (!review.getCustomer().getId().equals(currentUser.getId()) && currentUser.getRole() != UserEnum.ADMIN) {
            throw new AccessDeniedException("Bạn không có quyền xoá đánh giá này");
        }

        Caregiver lockedCaregiver = lockCaregiverOrThrow(review.getCaregiver().getId());

        reviewRepository.delete(review);
        reviewRepository.flush();

        recalculateAndSyncAverageRating(lockedCaregiver);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReviewResponse> getAllReviewsForAdmin(Integer rating, Long caregiverId, String keyword, Pageable pageable) {
        validateOptionalRating(rating);
        return reviewRepository.searchAllReviews(rating, caregiverId, keyword, pageable)
                .map(reviewMapper::toResponse);
    }


    private void recalculateAndSyncAverageRating(Caregiver lockedCaregiver) {
        Double avg = reviewRepository.calculateAverageRating(lockedCaregiver.getId());
        BigDecimal updatedAvg = (avg == null)
                ? DEFAULT_RATING
                : BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP);

        lockedCaregiver.setAvgRating(updatedAvg);
        caregiverRepository.save(lockedCaregiver);
    }

    private Caregiver lockCaregiverOrThrow(Long caregiverId) {
        return caregiverRepository.findByIdForUpdate(caregiverId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hồ sơ chăm sóc viên với ID: " + caregiverId));
    }

    private Review findReviewOrThrow(Long reviewId) {
        return reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đánh giá với ID: " + reviewId));
    }

    private User findUserOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản người dùng: " + username));
    }

    private void validateOptionalRating(Integer rating) {
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new BadRequestException("Số sao lọc phải nằm trong khoảng từ 1 đến 5");
        }
    }

    private String normalizeComment(String comment) {
        if (comment == null) {
            return null;
        }
        String trimmed = comment.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
