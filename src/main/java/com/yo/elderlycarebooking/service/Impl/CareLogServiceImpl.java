package com.yo.elderlycarebooking.service.Impl;

import com.yo.elderlycarebooking.common.exception.BadRequestException;
import com.yo.elderlycarebooking.common.exception.NotFoundException;
import com.yo.elderlycarebooking.domain.entity.Booking;
import com.yo.elderlycarebooking.domain.entity.CareLog;
import com.yo.elderlycarebooking.domain.entity.CareRecipient;
import com.yo.elderlycarebooking.domain.entity.User;
import com.yo.elderlycarebooking.domain.enumm.StatusBookingEnum;
import com.yo.elderlycarebooking.domain.enumm.UserEnum;
import com.yo.elderlycarebooking.dto.careLog.CareLogRequest;
import com.yo.elderlycarebooking.dto.careLog.CareLogResponse;
import com.yo.elderlycarebooking.dto.careLog.CareLogUpdateRequest;
import com.yo.elderlycarebooking.mapper.CareLogMapper;
import com.yo.elderlycarebooking.repository.BookingRepository;
import com.yo.elderlycarebooking.repository.CareLogRepository;
import com.yo.elderlycarebooking.repository.CareRecipientRepository;
import com.yo.elderlycarebooking.repository.auth.AuthUserRepository;
import com.yo.elderlycarebooking.service.CareLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CareLogServiceImpl  implements CareLogService {


    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final long GRACE_HOURS_AFTER_CHECKOUT = 2L;

    private final CareLogRepository careLogRepository;
    private final BookingRepository bookingRepository;
    private final CareRecipientRepository careRecipientRepository;
    private final AuthUserRepository userRepository;
    private final CareLogMapper careLogMapper;


    @Override
    @Transactional
    public CareLogResponse createCareLog(String username, CareLogRequest request) {
        User user = findUserOrThrow(username);

        Booking booking = findBookingOrThrow(request.bookingId());

        validateAssignedCaregiver(booking, user);
        validateEditableBookingWindow(booking);

        String meals = normalizeText(request.mealsIntake());
        String medications = normalizeText(request.medicationsGiven());
        String notes = normalizeText(request.caregiverNotes());

        validateMedicalData(
                request.bloodPressureSys(),
                request.bloodPressureDia(),
                request.heartRate(),
                request.temperature(),
                meals,
                medications,
                notes
        );

        CareLog careLog = careLogMapper.toEntity(request);

        careLog.setBooking(booking);
        careLog.setMealsIntake(meals);
        careLog.setMedicationsGiven(medications);
        careLog.setCaregiverNotes(notes);

        return careLogMapper.toResponse(careLogRepository.save(careLog));

    }

    @Override
    @Transactional(readOnly = true)
    public CareLogResponse getCareLogById(Long logId, String username) {
        User user = findUserOrThrow(username);
        CareLog careLog = findCareLogOrThrow(logId);

        validateBookingReadAccess(careLog.getBooking(), user);

        return careLogMapper.toResponse(careLog);
    }

    // Lấy toàn bộ nhật ký của 1 ca làm việc theo dòng thời gian mới nhất trước
    @Override
    @Transactional(readOnly = true)
    public List<CareLogResponse> getCareLogsByBookingId(Long bookingId, String username) {
        User currentUser = findUserOrThrow(username);
        Booking booking = findBookingOrThrow(bookingId);

        validateBookingReadAccess(booking, currentUser);

        return careLogRepository.findByBookingIdOrderByRecordedAtDesc(bookingId)
                .stream()
                .map(careLogMapper::toResponse)
                .toList();

    }
    // Xem lịch sử theo dõi sinh hiệu xuyên suốt các ca của 1 Người cao tuổi
    @Override
    @Transactional(readOnly = true)
    public Page<CareLogResponse> getCareLogsByRecipientId(Long recipientId, String username, Pageable pageable) {
        User user = findUserOrThrow(username);
        CareRecipient recipient = careRecipientRepository.findById(recipientId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy hồ sơ người cao tuổi với ID: " + recipientId));

        boolean isAuthorizedCaregiver = user.getRole() == UserEnum.CAREGIVER
                && bookingRepository.existsCaregiverAccessToRecipient(recipientId, user.getId());

        if (user.getRole() != UserEnum.ADMIN && !recipient.getCustomer().getId().equals(user.getId()) && !isAuthorizedCaregiver) {
            throw new AccessDeniedException("Bạn không có quyền xem lịch sử sinh hiệu của hồ sơ người cao tuổi này");
        }

        return careLogRepository.findByRecipientId(recipientId, pageable)
                .map(careLogMapper::toResponse);


    }

    @Override
    @Transactional
    public CareLogResponse updateCareLog(Long logId, String username, CareLogUpdateRequest request) {
        User user = findUserOrThrow(username);
        CareLog careLog = findCareLogOrThrow(logId);
        Booking booking = careLog.getBooking();

        validateAssignedCaregiver(booking, user);
        validateEditableBookingWindow(booking);

        String meals = normalizeText(request.mealsIntake());
        String medications = normalizeText(request.medicationsGiven());
        String notes = normalizeText(request.caregiverNotes());

        validateMedicalData(
                request.bloodPressureSys(),
                request.bloodPressureDia(),
                request.heartRate(),
                request.temperature(),
                meals,
                medications,
                notes
        );

        careLogMapper.updateEntityFromRequest(request, careLog);
        careLog.setMealsIntake(meals);
        careLog.setMedicationsGiven(medications);
        careLog.setCaregiverNotes(notes);

        return careLogMapper.toResponse(careLogRepository.save(careLog));

    }

    @Override
    @Transactional
    public void deleteCareLog(Long logId, String username) {
        User user = findUserOrThrow(username);
        CareLog careLog = findCareLogOrThrow(logId);
        Booking booking = careLog.getBooking();

        if (user.getRole() != UserEnum.ADMIN) {
            validateAssignedCaregiver(booking, user);
            if (booking.getStatus() != StatusBookingEnum.IN_PROGRESS) {
                throw new BadRequestException("Chăm sóc viên chỉ được phép xoá nhật ký nhập nhầm khi ca làm đang diễn ra (IN_PROGRESS)");
            }
        }

        careLogRepository.delete(careLog);

    }

    @Override
    @Transactional
    public Page<CareLogResponse> getAllCareLogsForAdmin(Long bookingId, Long recipientId, String keyword, Pageable pageable) {
        return careLogRepository.searchAllCareLogs(bookingId, recipientId, keyword, pageable)
                .map(careLogMapper::toResponse);

    }


    private void validateAssignedCaregiver(Booking booking, User currentUser) {
        if (booking.getCaregiver() == null
                || !booking.getCaregiver().getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Chỉ chăm sóc viên phụ trách trực tiếp ca làm việc này mới được ghi hoặc chỉnh sửa nhật ký");
        }
    }

    private void validateEditableBookingWindow(Booking booking) {
        if (booking.getStatus() == StatusBookingEnum.IN_PROGRESS) {
            return;
        }

        if (booking.getStatus() == StatusBookingEnum.COMPLETED && booking.getCheckOutTime() != null) {
            LocalDateTime deadline = booking.getCheckOutTime().toLocalDateTime().plusHours(GRACE_HOURS_AFTER_CHECKOUT);
            if (!LocalDateTime.now(VN_ZONE).isAfter(deadline)) {
                return;
            }
            throw new BadRequestException("Nhật ký ca làm đã bị niêm phong (quá 2 giờ kể từ thời điểm check-out)");
        }

        throw new BadRequestException("Chỉ có thể ghi hoặc chỉnh sửa nhật ký khi ca làm đang diễn ra (IN_PROGRESS) hoặc trong 2 giờ sau khi hoàn thành");
    }

    private void validateMedicalData(
            Integer sys,
            Integer dia,
            Integer heartRate,
            BigDecimal temperature,
            String meals,
            String medications,
            String notes
    ) {
        boolean hasAnyData = sys != null || dia != null || heartRate != null || temperature != null
                || meals != null || medications != null || notes != null;

        if (!hasAnyData) {
            throw new BadRequestException("Nhật ký ca làm phải có ít nhất một thông tin sinh hiệu, bữa ăn, thuốc hoặc ghi chú");
        }

        if ((sys != null) != (dia != null)) {
            throw new BadRequestException("Huyết áp tâm thu (bloodPressureSys) và tâm trương (bloodPressureDia) phải được nhập cùng nhau");
        }

        if (sys != null && sys <= dia) {
            throw new BadRequestException("Huyết áp tâm thu phải lớn hơn huyết áp tâm trương (VD: 120/80)");
        }
    }

    private void validateBookingReadAccess(Booking booking, User currentUser) {
        boolean isAssignedCaregiver = booking.getCaregiver() != null
                && booking.getCaregiver().getUser().getId().equals(currentUser.getId());

        if (currentUser.getRole() != UserEnum.ADMIN && !booking.getCustomer().getId().equals(currentUser.getId()) && !isAssignedCaregiver) {
            throw new AccessDeniedException("Bạn không có quyền xem nhật ký chăm sóc của đơn đặt lịch này");
        }
    }

    private CareLog findCareLogOrThrow(Long logId) {
        return careLogRepository.findById(logId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhật ký ca làm với ID: " + logId));
    }

    private Booking findBookingOrThrow(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn đặt lịch với ID: " + bookingId));
    }

    private User findUserOrThrow(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tài khoản người dùng: " + username));
    }

    private String normalizeText(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
