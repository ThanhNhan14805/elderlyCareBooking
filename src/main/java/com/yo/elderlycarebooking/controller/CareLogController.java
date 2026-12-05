package com.yo.elderlycarebooking.controller;

import com.yo.elderlycarebooking.common.ApiResponse;
import com.yo.elderlycarebooking.dto.careLog.CareLogRequest;
import com.yo.elderlycarebooking.dto.careLog.CareLogResponse;
import com.yo.elderlycarebooking.dto.careLog.CareLogUpdateRequest;
import com.yo.elderlycarebooking.service.CareLogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/care-logs")
@RequiredArgsConstructor
public class CareLogController {

    private final CareLogService careLogService;

    // Điều dưỡng phụ trách ghi nhận mới sinh hiệu / ăn uống / thuốc trong ca trực
    @PostMapping
    @PreAuthorize("hasRole('CAREGIVER')")
    public ApiResponse<CareLogResponse> createCareLog(
            Authentication authentication,
            @Valid @RequestBody CareLogRequest request
    ) {
        return ApiResponse.success(
                "Ghi nhận nhật ký ca làm thành công",
                careLogService.createCareLog(authentication.getName(), request)
        );
    }

    //  Xem chi tiết 1 bản ghi nhật ký
    @GetMapping("/{id}")
    public ApiResponse<CareLogResponse> getCareLogById(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy chi tiết nhật ký ca làm thành công",
                careLogService.getCareLogById(id, authentication.getName())
        );
    }

    //  Xem toàn bộ danh sách nhật ký theo dòng thời gian của 1 đơn đặt lịch
    @GetMapping("/booking/{bookingId}")
    public ApiResponse<List<CareLogResponse>> getCareLogsByBookingId(
            @PathVariable Long bookingId,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy danh sách nhật ký theo đơn đặt lịch thành công",
                careLogService.getCareLogsByBookingId(bookingId, authentication.getName())
        );
    }

    // Xem lịch sử theo dõi sinh hiệu xuyên suốt nhiều ca của 1 Người cao tuổi
    @GetMapping("/recipient/{recipientId}")
    public ApiResponse<Page<CareLogResponse>> getCareLogsByRecipientId(
            @PathVariable Long recipientId,
            Authentication authentication,
            @PageableDefault(size = 10, sort = "recordedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy lịch sử sinh hiệu của người cao tuổi thành công",
                careLogService.getCareLogsByRecipientId(recipientId, authentication.getName(), pageable)
        );
    }

    // Điều dưỡng phụ trách cập nhật bản ghi nhật ký
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CAREGIVER')")
    public ApiResponse<CareLogResponse> updateCareLog(
            @PathVariable Long id,
            Authentication authentication,
            @Valid @RequestBody CareLogUpdateRequest request
    ) {
        return ApiResponse.success(
                "Cập nhật nhật ký ca làm thành công",
                careLogService.updateCareLog(id, authentication.getName(), request)
        );
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('CAREGIVER', 'ADMIN')")
    public ApiResponse<Void> deleteCareLog(
            @PathVariable Long id,
            Authentication authentication
    ) {
        careLogService.deleteCareLog(id, authentication.getName());
        return ApiResponse.success("Xoá nhật ký ca làm thành công", null);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Page<CareLogResponse>> getAllCareLogsForAdmin(
            @RequestParam(required = false) Long bookingId,
            @RequestParam(required = false) Long recipientId,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 10, sort = "recordedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ApiResponse.success(
                "Lấy toàn bộ danh sách nhật ký ca làm thành công",
                careLogService.getAllCareLogsForAdmin(bookingId, recipientId, keyword, pageable)
        );
    }
}
