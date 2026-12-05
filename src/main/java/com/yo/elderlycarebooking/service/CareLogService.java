package com.yo.elderlycarebooking.service;

import com.yo.elderlycarebooking.dto.careLog.CareLogRequest;
import com.yo.elderlycarebooking.dto.careLog.CareLogResponse;
import com.yo.elderlycarebooking.dto.careLog.CareLogUpdateRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface CareLogService {

    CareLogResponse createCareLog(String username, CareLogRequest request);

    CareLogResponse getCareLogById(Long logId, String username);

    List<CareLogResponse> getCareLogsByBookingId(Long bookingId, String username);

    Page<CareLogResponse> getCareLogsByRecipientId(Long recipientId, String username, Pageable pageable);

    CareLogResponse updateCareLog(Long logId, String username, CareLogUpdateRequest request);

    void deleteCareLog(Long logId, String username);

    Page<CareLogResponse> getAllCareLogsForAdmin(Long bookingId, Long recipientId, String keyword, Pageable pageable);
}
