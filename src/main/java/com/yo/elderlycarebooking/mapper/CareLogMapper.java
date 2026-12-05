package com.yo.elderlycarebooking.mapper;

import com.yo.elderlycarebooking.domain.entity.CareLog;
import com.yo.elderlycarebooking.dto.careLog.CareLogRequest;
import com.yo.elderlycarebooking.dto.careLog.CareLogResponse;
import com.yo.elderlycarebooking.dto.careLog.CareLogUpdateRequest;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Mapper(componentModel = "spring")
public interface CareLogMapper {

    BigDecimal FEVER_THRESHOLD = new BigDecimal("37.5");
    BigDecimal HYPOTHERMIA_THRESHOLD = new BigDecimal("35.5");

    //  Chuyển CareLog (Entity) -> CareLogResponse (DTO)
    @Mapping(source = "id", target = "logId")
    @Mapping(source = "booking.id", target = "bookingId")
    @Mapping(source = "booking.bookingCode", target = "bookingCode")
    @Mapping(source = "booking.recipient.id", target = "recipientId")
    @Mapping(source = "booking.recipient.fullName", target = "recipientName")
    @Mapping(source = "booking.caregiver.id", target = "caregiverId")
    @Mapping(source = "booking.caregiver.user.fullName", target = "caregiverName")
    @Mapping(target = "abnormalVitals", expression = "java(hasAbnormalVitals(careLog))")
    @Mapping(target = "healthWarning", expression = "java(buildHealthWarning(careLog))")
    CareLogResponse toResponse(CareLog careLog);

    // Chuyển CareLogRequest (DTO) -> CareLog (Entity)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "booking", ignore = true)
    @Mapping(target = "recordedAt", expression = "java(java.sql.Timestamp.from(java.time.Instant.now()))")
    CareLog toEntity(CareLogRequest request);

    // Cập nhật CareLog hiện có từ CareLogUpdateRequest
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "booking", ignore = true)
    @Mapping(target = "recordedAt", ignore = true)
    void updateEntityFromRequest(CareLogUpdateRequest request, @MappingTarget CareLog careLog);

    // CareLogMapper là một interface muốn viết một hàm có sẵn logic xử lý bên trong interface thì dùng từ khóa default

    // Được phép để ở Mapper: Khi nó chỉ là dữ liệu suy diễn hiển thị (Derived field) tính thuần túy từ các trường có sẵn trong chính Entity đó (không gọi Repository, không sửa DB, không phụ thuộc user đang đăng nhập)


    // tự động cảnh báo tình trạng sức khỏe
    default boolean hasAbnormalVitals(CareLog careLog) {
        return buildHealthWarning(careLog) != null;
    }

    default String buildHealthWarning(CareLog careLog) {
        if (careLog == null) {
            return null;
        }
        List<String> warnings = new ArrayList<>();

        Integer sys = careLog.getBloodPressureSys();
        Integer dia = careLog.getBloodPressureDia();
        if (sys != null && dia != null) {
            if (sys >= 140 || dia >= 90) {
                warnings.add("Huyết áp cao (" + sys + "/" + dia + " mmHg)");
            } else if (sys < 90 || dia < 60) {
                warnings.add("Huyết áp thấp (" + sys + "/" + dia + " mmHg)");
            }
        }

        Integer hr = careLog.getHeartRate();
        if (hr != null) {
            if (hr > 100) {
                warnings.add("Nhịp tim nhanh (" + hr + " bpm)");
            } else if (hr < 50) {
                warnings.add("Nhịp tim chậm (" + hr + " bpm)");
            }
        }

        BigDecimal temp = careLog.getTemperature();
        if (temp != null) {
            if (temp.compareTo(FEVER_THRESHOLD) >= 0) {
                warnings.add("Sốt / Thân nhiệt cao (" + temp + "°C)");
            } else if (temp.compareTo(HYPOTHERMIA_THRESHOLD) < 0) {
                warnings.add("Hạ thân nhiệt (" + temp + "°C)");
            }
        }

        return warnings.isEmpty() ? null : String.join("; ", warnings);
    }
}
