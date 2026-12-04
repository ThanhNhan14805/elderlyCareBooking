package com.yo.elderlycarebooking.mapper;

import com.yo.elderlycarebooking.domain.entity.Review;
import com.yo.elderlycarebooking.dto.review.ReviewRequest;
import com.yo.elderlycarebooking.dto.review.ReviewResponse;
import com.yo.elderlycarebooking.dto.review.ReviewUpdateRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface ReviewMapper {

    //  Chuyển Review (Entity) -> ReviewResponse (DTO)
    @Mapping(source = "id", target = "reviewId")
    @Mapping(source = "booking.id", target = "bookingId")
    @Mapping(source = "booking.bookingCode", target = "bookingCode")
    @Mapping(source = "customer.id", target = "customerId")
    @Mapping(source = "customer.fullName", target = "customerName")
    @Mapping(source = "caregiver.id", target = "caregiverId")
    @Mapping(source = "caregiver.user.fullName", target = "caregiverName")
    ReviewResponse toResponse(Review review);

    //  Chuyển ReviewRequest (DTO) -> Review (Entity) khi tạo đánh giá mới
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "booking", ignore = true)
    @Mapping(target = "customer", ignore = true)
    @Mapping(target = "caregiver", ignore = true)
    @Mapping(target = "createdAt", expression = "java(java.sql.Timestamp.from(java.time.Instant.now()))")
    Review toEntity(ReviewRequest request);

    //  Cập nhật thông tin đánh giá từ ReviewUpdateRequest vào Entity hiện có
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "booking", ignore = true)
    @Mapping(target = "customer", ignore = true)
    @Mapping(target = "caregiver", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    void updateEntityFromRequest(ReviewUpdateRequest request, @MappingTarget Review review);
}
