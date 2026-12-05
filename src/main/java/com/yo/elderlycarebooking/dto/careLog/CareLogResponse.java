package com.yo.elderlycarebooking.dto.careLog;

import java.math.BigDecimal;
import java.sql.Timestamp;

public record CareLogResponse(
                Long logId,
                Long bookingId,
                String bookingCode,
                Long recipientId,
                String recipientName,
                Long caregiverId,
                String caregiverName,
                Integer bloodPressureSys, // huyết áp tâm thu
                Integer bloodPressureDia, // huyết áp tâm trương
                Integer heartRate, // nhịp tim
                BigDecimal temperature, // thân nhiệt
                String mealsIntake, // tình trạng ăn uống
                String medicationsGiven, // thuốc
                String caregiverNotes,
                Boolean abnormalVitals, // Cờ báo chỉ số sinh hiệu bất thường
                String healthWarning, // Nội dung cảnh báo sức khỏe chi tiết
                Timestamp recordedAt) {
}
