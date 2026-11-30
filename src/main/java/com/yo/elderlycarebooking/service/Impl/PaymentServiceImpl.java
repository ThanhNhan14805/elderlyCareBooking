package com.yo.elderlycarebooking.service.Impl;

import com.yo.elderlycarebooking.common.PaymentCryptoUtils;
import com.yo.elderlycarebooking.common.exception.BadRequestException;
import com.yo.elderlycarebooking.common.exception.ConflictException;
import com.yo.elderlycarebooking.common.exception.NotFoundException;
import com.yo.elderlycarebooking.config.AppPaymentProperties;
import com.yo.elderlycarebooking.domain.entity.Booking;
import com.yo.elderlycarebooking.domain.entity.Payment;
import com.yo.elderlycarebooking.domain.entity.User;
import com.yo.elderlycarebooking.domain.enumm.*;
import com.yo.elderlycarebooking.dto.payment.*;
import com.yo.elderlycarebooking.mapper.PaymentMapper;
import com.yo.elderlycarebooking.repository.BookingRepository;
import com.yo.elderlycarebooking.repository.PaymentRepository;
import com.yo.elderlycarebooking.repository.auth.AuthUserRepository;
import com.yo.elderlycarebooking.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNP_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final AuthUserRepository authUserRepository;
    private final AppPaymentProperties paymentProperties;
    private final PaymentMapper paymentMapper;

    // RestClient: Giao tiếp với các API bên ngoài (MoMo / VNPay / ..)
    private final RestClient restClient = RestClient.create();

    // 1. KHỞI TẠO GIAO DỊCH BẢO MẬT (HIỆU LỰC MÃ QR ĐÚNG 15 PHÚT)
    @Override
    @Transactional
    public PaymentResponse initiatePayment(String username, PaymentRequest request, HttpServletRequest servletRequest) {
        Booking booking = bookingRepository.findById(request.bookingId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn đặt lịch với ID: " + request.bookingId()));

        if(!booking.getCustomer().getUsername().equals(username)){
            throw new AccessDeniedException("Bạn chỉ được phép thanh toán cho đơn đặt lịch của chính mình");
        }
        if (booking.getStatus() == StatusBookingEnum.CANCELLED) {
            throw new BadRequestException("Không thể thanh toán cho đơn đặt lịch đã bị huỷ");
        }
        if(booking.getPaymentStatus() == PaymentStatusEnum.PAID){
            throw new ConflictException("Đơn đặt lịch này đã được thanh toán thành công");
        }

        // Huỷ bỏ các phiên PENDING cũ chưa hoàn tất của cùng đơn hàng trước khi tạo mã
        // QR mới
        List<Payment> existingPayments = paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(booking.getId());
        for (Payment oldPayment : existingPayments) {
            if (oldPayment.getStatus() == PaymentTransactionStatusEnum.PENDING) {
                oldPayment.setStatus(PaymentTransactionStatusEnum.FAILED);
                oldPayment.setGatewayResponse("{\"message\":\"Superseded by a new payment attempt\"}");
                paymentRepository.save(oldPayment);
            }
        }

        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        Timestamp nowTs = Timestamp.valueOf(now);
        Timestamp expiresAt = request.paymentMethod() == PaymentMethodEnum.CASH
                ? null : Timestamp.valueOf(now.plusMinutes(paymentProperties.qrExpireMinutes()));
        String txnCode = "BKG-" + booking.getId() + "-" + request.paymentMethod().name() + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Payment payment = Payment.builder()
                .booking(booking)
                .transactionCode(txnCode)
                .amount(booking.getTotalPrice())
                .paymentMethod(request.paymentMethod())
                .status(PaymentTransactionStatusEnum.PENDING)
                .paidAt(null)
                .gatewayResponse(null)
                .createdAt(nowTs)
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        // Tạo QR
        String paymentUrl = switch (request.paymentMethod()){
            case VNPAY -> buildVnPaySandboxUrl(savedPayment, servletRequest, null, now);
            case CREDIT_CARD -> buildVnPaySandboxUrl(savedPayment, servletRequest, "INTCARD", now);
            case MOMO -> callMoMoSandboxCreateOrder(savedPayment);
            case CASH -> null;
        };
        return paymentMapper.toInitResponse(savedPayment, paymentUrl, expiresAt);

    }

    // 2. VNPAY SANDBOX v2.1.0 — RETURN URL & IPN WEBHOOK (HMAC-SHA512)
    @Override
    @Transactional(readOnly = true)
    public String handleVnPayReturn(Map<String, String> params) {
        if (!verifyVnPaySignature(new HashMap<>(params))) {
            throw new BadRequestException("Chữ ký VNPay không hợp lệ (dữ liệu trên trình duyệt có dấu hiệu giả mạo)");
        }
        String responseCode = params.get("vnp_ResponseCode");
        if ("00".equals(responseCode)) {
            return "Giao dịch đã được ghi nhận trên VNPay. Trạng thái đơn hàng sẽ tự động cập nhật qua kênh IPN.";
        }
        return "Giao dịch thanh toán VNPay thất bại hoặc đã hết hạn 15 phút quét mã QR (Mã lỗi: " + responseCode + ").";
    }

    @Override
    @Transactional
    public Map<String, String> handleVnPayIpn(Map<String, String> params) {
        Map<String, String> response = new LinkedHashMap<>();
        try {
            if (!verifyVnPaySignature(new HashMap<>(params))) {
                response.put("RspCode", "97");
                response.put("Message", "Invalid Checksum");
                return response;
            }

            String txnRef = params.get("vnp_TxnRef");
            String responseCode = params.get("vnp_ResponseCode");
            String vnpAmountStr = params.get("vnp_Amount");

            Optional<Payment> optionalPayment = paymentRepository.findByTransactionCodeForUpdate(txnRef);
            if (optionalPayment.isEmpty()) {
                response.put("RspCode", "01");
                response.put("Message", "Order Not Found");
                return response;
            }

            Payment payment = optionalPayment.get();

            long vnpAmountLong = Long.parseLong(vnpAmountStr);
            long dbAmountX100 = payment.getAmount().multiply(BigDecimal.valueOf(100)).longValue();
            if (vnpAmountLong != dbAmountX100) {
                response.put("RspCode", "04");
                response.put("Message", "Invalid Amount");
                return response;
            }

            if (payment.getStatus() != PaymentTransactionStatusEnum.PENDING) {
                response.put("RspCode", "02");
                response.put("Message", "Order already confirmed");
                return response;
            }

            LocalDateTime now = LocalDateTime.now(VN_ZONE);
            if (isQrExpired(payment, now)) {
                payment.setStatus(PaymentTransactionStatusEnum.FAILED);
                payment.setGatewayResponse("{\"message\":\"QR payment expired after "
                        + paymentProperties.qrExpireMinutes() + " minutes\"}");
                paymentRepository.save(payment);
                response.put("RspCode", "02");
                response.put("Message", "QR Payment Expired");
                return response;
            }

            Timestamp nowTs = Timestamp.valueOf(now);
            payment.setGatewayResponse(String.format(
                    "{\"vnp_ResponseCode\":\"%s\",\"vnp_TransactionNo\":\"%s\",\"vnp_BankCode\":\"%s\"}",
                    responseCode,
                    params.getOrDefault("vnp_TransactionNo", ""),
                    params.getOrDefault("vnp_BankCode", "")));

            if ("00".equals(responseCode)) {
                payment.setStatus(PaymentTransactionStatusEnum.SUCCESS);
                payment.setPaidAt(nowTs);

                Booking booking = payment.getBooking();
                booking.setPaymentStatus(PaymentStatusEnum.PAID);
                bookingRepository.save(booking);
            } else {
                payment.setStatus(PaymentTransactionStatusEnum.FAILED);
            }
            paymentRepository.save(payment);

            response.put("RspCode", "00");
            response.put("Message", "Confirm Success");
            return response;
        } catch (Exception e) {
            response.put("RspCode", "99");
            response.put("Message", "Unknown Error");
            return response;
        }
    }

    // 3. MOMO SANDBOX v2 AIO — RETURN URL & IPN WEBHOOK (HMAC-SHA256)
    // MoMo gom toàn bộ thông tin giao dịch  nối lại thành 1 chuỗi rawHash rồi trộn với secretKey qua thuật toán
    // băm HMAC-SHA256 để ra chuỗi chữ ký signature (64 ký tự hex), gửi kèm trong gói IPN
    @Override
    @Transactional(readOnly = true)
    public String handleMoMoReturn(Map<String, String> params) {
        // params.get("signature"): lấy chữ ký được trả về từ MoMo
        String receivedSig = params.get("signature");
        String rawHash = buildMoMoCallbackRawHash(
                // getOrDefault: lấy giá trị của tham số, nếu không có thì lấy giá trị mặc định
                params.getOrDefault("amount", ""),
                params.getOrDefault("extraData", ""),
                params.getOrDefault("message", ""),
                params.getOrDefault("orderId", ""),
                params.getOrDefault("orderInfo", ""),
                params.getOrDefault("orderType", ""),
                params.getOrDefault("partnerCode", ""),
                params.getOrDefault("payType", ""),
                params.getOrDefault("requestId", ""),
                params.getOrDefault("responseTime", ""),
                params.getOrDefault("resultCode", ""),
                params.getOrDefault("transId", ""));
        String expectedSig = PaymentCryptoUtils.hmacSHA256(paymentProperties.momo().secretKey(), rawHash);
        if (!PaymentCryptoUtils.constantTimeEquals(expectedSig, receivedSig)) {
            throw new BadRequestException("Chữ ký MoMo không hợp lệ (dữ liệu trên trình duyệt có dấu hiệu giả mạo)");
        }

        if ("0".equals(params.get("resultCode"))) {
            return "Giao dịch MoMo thành công. Hệ thống sẽ cập nhật trạng thái đơn qua IPN.";
        }
        return "Giao dịch MoMo thất bại hoặc đã hết hạn 15 phút quét mã QR (Mã lỗi: " + params.get("resultCode") + ").";
    }

    @Override
    @Transactional
    public PaymentResponse handleMoMoIpn(MoMoIpnRequest ipn) {
        String rawHash = buildMoMoCallbackRawHash(
                String.valueOf(ipn.amount()),
                ipn.extraData() != null ? ipn.extraData() : "",
                ipn.message() != null ? ipn.message() : "",
                ipn.orderId(),
                ipn.orderInfo() != null ? ipn.orderInfo() : "",
                ipn.orderType() != null ? ipn.orderType() : "",
                ipn.partnerCode(),
                ipn.payType() != null ? ipn.payType() : "",
                ipn.requestId(),
                String.valueOf(ipn.responseTime()),
                String.valueOf(ipn.resultCode()),
                String.valueOf(ipn.transId()));

        String expectedSig = PaymentCryptoUtils.hmacSHA256(paymentProperties.momo().secretKey(), rawHash);
        if (!PaymentCryptoUtils.constantTimeEquals(expectedSig, ipn.signature())) {
            throw new BadRequestException("Chữ ký bảo mật (signature) từ cổng MoMo IPN không hợp lệ");
        }

        Payment payment = paymentRepository.findByTransactionCodeForUpdate(ipn.orderId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch với orderId: " + ipn.orderId()));

        if (payment.getStatus() == PaymentTransactionStatusEnum.SUCCESS
                || payment.getStatus() == PaymentTransactionStatusEnum.REFUNDED) {
            return paymentMapper.toResponse(payment);
        }

        if (payment.getAmount().longValue() != ipn.amount()) {
            throw new BadRequestException("Số tiền phản hồi từ MoMo IPN không khớp với đơn hàng gốc");
        }

        LocalDateTime now = LocalDateTime.now(VN_ZONE);
        if (isQrExpired(payment, now)) {
            payment.setStatus(PaymentTransactionStatusEnum.FAILED);
            payment.setGatewayResponse(
                    "{\"message\":\"QR payment expired after " + paymentProperties.qrExpireMinutes() + " minutes\"}");
            paymentRepository.save(payment);
            throw new BadRequestException(
                    "Phiên quét mã QR đã hết hạn sau " + paymentProperties.qrExpireMinutes() + " phút");
        }

        Timestamp nowTs = Timestamp.valueOf(now);
        payment.setGatewayResponse(String.format(
                "{\"resultCode\":%d,\"transId\":%d,\"payType\":\"%s\",\"message\":\"%s\"}",
                ipn.resultCode(),
                ipn.transId(),
                ipn.payType() != null ? ipn.payType() : "",
                ipn.message() != null ? ipn.message() : ""));

        if (ipn.resultCode() == 0) {
            payment.setStatus(PaymentTransactionStatusEnum.SUCCESS);
            payment.setPaidAt(nowTs);

            Booking booking = payment.getBooking();
            booking.setPaymentStatus(PaymentStatusEnum.PAID);
            bookingRepository.save(booking);
        } else {
            payment.setStatus(PaymentTransactionStatusEnum.FAILED);
        }

        return paymentMapper.toResponse(paymentRepository.save(payment));
    }

    // 4. SCHEDULED JOB: TỰ ĐỘNG HẾT HẠN MÃ QR SAU 15 PHÚT (CHẠY MỖI 60 GIÂY)
    @Scheduled(fixedRate = 60_000)
    @Transactional
    public void autoExpireOverdueQrPayments() {
        LocalDateTime cutoff = LocalDateTime.now(VN_ZONE).minusMinutes(paymentProperties.qrExpireMinutes());
        paymentRepository.expireOverdueQrPayments(Timestamp.valueOf(cutoff));
    }

    // 5. LỊCH SỬ GIAO DỊCH & ĐỒNG BỘ VÒNG ĐỜI BOOKING
    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByBookingId(Long bookingId, String username) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn đặt lịch với ID: " + bookingId));

        User currentUser = authUserRepository.findByUsername(username)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));

        if (currentUser.getRole() == UserEnum.CUSTOMER
                && !booking.getCustomer().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Bạn không có quyền xem lịch sử giao dịch của khách hàng khác");
        }

        if (currentUser.getRole() == UserEnum.CAREGIVER
                && (booking.getCaregiver() == null
                || !booking.getCaregiver().getUser().getId().equals(currentUser.getId()))) {
            throw new AccessDeniedException("Bạn không có quyền xem lịch sử giao dịch của đơn này");
        }

        return paymentMapper.toResponseList(
                paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(bookingId));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> getMyPayments(String username, PaymentTransactionStatusEnum status,
                                               Pageable pageable) {
        return paymentRepository.findMyPayments(username, status, pageable)
                .map(paymentMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<PaymentResponse> getAllPaymentsForAdmin(
            PaymentTransactionStatusEnum status,
            PaymentMethodEnum paymentMethod,
            String keyword,
            Pageable pageable) {
        String cleanKeyword = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return paymentRepository.searchAllPayments(status, paymentMethod, cleanKeyword, pageable)
                .map(paymentMapper::toResponse);
    }

    @Override
    @Transactional
    public void completePendingCashPaymentsOnCheckout(Booking booking) {
        if (booking.getPaymentStatus() != PaymentStatusEnum.UNPAID) {
            return;
        }
        Timestamp nowTs = Timestamp.valueOf(LocalDateTime.now(VN_ZONE));
        List<Payment> payments = paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(booking.getId());

        for (Payment p : payments) {
            if (p.getStatus() == PaymentTransactionStatusEnum.PENDING
                    && p.getPaymentMethod() == PaymentMethodEnum.CASH) {
                p.setStatus(PaymentTransactionStatusEnum.SUCCESS);
                p.setPaidAt(nowTs);
                p.setGatewayResponse("{\"note\":\"Cash collected by caregiver upon shift completion\"}");
                paymentRepository.save(p);
                booking.setPaymentStatus(PaymentStatusEnum.PAID);
            }
        }
    }

    @Override
    @Transactional
    public void handleBookingCancellation(Booking booking) {
        List<Payment> payments = paymentRepository.findAllByBookingIdOrderByCreatedAtDesc(booking.getId());
        if (booking.getPaymentStatus() == PaymentStatusEnum.PAID) {
            booking.setPaymentStatus(PaymentStatusEnum.REFUNDED);
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatusEnum.SUCCESS) {
                    p.setStatus(PaymentTransactionStatusEnum.REFUNDED);
                    p.setGatewayResponse("{\"message\":\"Refunded due to booking cancellation\"}");
                    paymentRepository.save(p);
                }
            }
        } else {
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatusEnum.PENDING) {
                    p.setStatus(PaymentTransactionStatusEnum.FAILED);
                    p.setGatewayResponse("{\"message\":\"Cancelled before payment completion\"}");
                    paymentRepository.save(p);
                }
            }
        }
    }

    // Kiểm tra mã QR đã quá thời gian hiệu lực (15 phút) hay chưa
    private boolean isQrExpired(Payment payment, LocalDateTime now) {
        if (payment.getPaymentMethod() == PaymentMethodEnum.CASH || payment.getCreatedAt() == null) {
            return false;
        }
        LocalDateTime expireDeadline = payment.getCreatedAt().toLocalDateTime()
                .plusMinutes(paymentProperties.qrExpireMinutes());
        return now.isAfter(expireDeadline);
    }

    //===========================================================================
    // CỐ ĐỊNH VNPay: vnp_Version, vnp_Command, vnp_TmnCode, vnp_Amount, vnp_CurrCode, vnp_TxnRef, vnp_OrderInfo, vnp_OrderType, vnp_Locale, vnp_ReturnUrl, vnp_IpAddr, vnp_CreateDate, vnp_ExpireDate, vnp_ResponseCode, vnp_TransactionNo, vnp_SecureHash, và cả 2 chữ trả về IPN là RspCode, Message
    //===========================================================================


    // Đóng gói thông tin đơn hàng thành đường link thanh toán chuẩn VNPay v2.1.0
    // kèm chữ ký số
    private String buildVnPaySandboxUrl(Payment payment, HttpServletRequest servletRequest, String bankCode,
                                        LocalDateTime now) {
        AppPaymentProperties.VnPayProperties vnp = paymentProperties.vnpay();
        // Quy định bắt buộc của tài liệu VNPay: phải nhân số tiền với 100 để triệt tiêu
        // phần thập phân
        // (VD: 450.000đ phải truyền lên VNPay là 45000000).
        long amountX100 = payment.getAmount().multiply(BigDecimal.valueOf(100)).longValue();

        Map<String, String> vnpParams = new HashMap<>();

        vnpParams.put("vnp_Version", vnp.version()); // phiên bản API
        vnpParams.put("vnp_Command", vnp.command()); // lệnh thanh toán
        vnpParams.put("vnp_TmnCode", vnp.tmnCode()); // Mã định danh website của VNPay cấp
        vnpParams.put("vnp_Amount", String.valueOf(amountX100)); // Số tiền thanh toán theo VNĐ (đã nhân 100)
        vnpParams.put("vnp_CurrCode", "VND"); // Loại tiền tệ (bắt buộc là VND)
        if (bankCode != null && !bankCode.isBlank()) {
            vnpParams.put("vnp_BankCode", bankCode); // Mã ngân hàng
        }
        vnpParams.put("vnp_TxnRef", payment.getTransactionCode()); // Mã giao dịch duy nhất của hệ thống
        vnpParams.put("vnp_OrderInfo", "Thanh toan don cham soc " + payment.getBooking().getBookingCode()); // Mô tả đơn hàng
        vnpParams.put("vnp_OrderType", "other"); // Loại đơn hàng
        vnpParams.put("vnp_Locale", "vn"); // hiển thị giao diện tiếng Việt
        vnpParams.put("vnp_ReturnUrl", vnp.returnUrl()); // Link VNPay sẽ chuyển hướng trình duyệt về sau khi thanh toán xong
        vnpParams.put("vnp_IpAddr", PaymentCryptoUtils.extractClientIp(servletRequest)); // IP của khách hàng
        vnpParams.put("vnp_CreateDate", now.format(VNP_TIME_FMT)); // Thời gian tạo giao dịch
        vnpParams.put("vnp_ExpireDate", now.plusMinutes(paymentProperties.qrExpireMinutes()).format(VNP_TIME_FMT)); // Thời gian hết hạn giao dịch ( 15 phút)

        // (Quy tắc bắt buộc của VNPay: Lấy toàn bộ tên các tham số ra một danh sách và sắp xếp A ➔ Z giống hệt nhau thì
        // băm chữ ký mới khớp!)
        List<String> fieldNames = new ArrayList<>(vnpParams.keySet());
        Collections.sort(fieldNames);

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();
        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = vnpParams.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                // URLEncoder: Mã hoá các ký tự đặc biệt/khoảng trắng sang chuẩn URL (VD dấu cách " " thành
                // "+")
                String encodedName = URLEncoder.encode(fieldName, StandardCharsets.US_ASCII);
                String encodedValue = URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII);

                hashData.append(fieldName).append('=').append(encodedValue);
                query.append(encodedName).append('=').append(encodedValue);

                if (itr.hasNext()) {
                    hashData.append('&');
                    query.append('&');
                }
            }
        }

        String secureHash = PaymentCryptoUtils.hmacSHA512(vnp.hashSecret(), hashData.toString());
        return vnp.payUrl() + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    // Kiểm tra xem dữ liệu mà VNPay gửi ngược về (vnpay-return / vnpay-ipn)
    // là hàng thật của VNPay hay bị chỉnh sửa giả mạo.
    private boolean verifyVnPaySignature(Map<String, String> params) {
        // Lấy chữ ký vnp_SecureHash mà VNPay gửi kèm ra, đồng thời xoá nó khỏi params
        String receivedHash = params.remove("vnp_SecureHash");
        params.remove("vnp_SecureHashType");

        if (receivedHash == null || receivedHash.isBlank()) {
            return false;
        }

        List<String> fieldNames = new ArrayList<>(params.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();

        for (String fieldName : fieldNames) {
            String fieldValue = params.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                if (!hashData.isEmpty()) {
                    hashData.append('&');
                }
                hashData.append(fieldName)
                        .append('=')
                        .append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
            }
        }

        String computedHash = PaymentCryptoUtils.hmacSHA512(paymentProperties.vnpay().hashSecret(),
                hashData.toString());
        return PaymentCryptoUtils.constantTimeEquals(computedHash, receivedHash);
    }


    //===========================================================================
    // CỐ ĐỊNH VNPay: partnerCode, accessKey, requestId, amount, orderId, orderInfo, redirectUrl, ipnUrl, requestType, extraData, lang, signature, message, orderType, payType, responseTime, resultCode, transId, payUrl
    //===========================================================================


    // Ký dữ liệu bằng HMAC-SHA256 và gọi API POST trực tiếp sang máy chủ MoMo
    // Sandbox để xin link trang mã QR (payUrl).
    private String callMoMoSandboxCreateOrder(Payment payment) {
        AppPaymentProperties.MoMoProperties momo = paymentProperties.momo();
        String orderId = payment.getTransactionCode();
        String requestId = UUID.randomUUID().toString(); // Mã định danh duy nhất cho lần gọi API này sang MoMo
        long amount = payment.getAmount().longValue();
        String orderInfo = "Thanh Toán Đơn Chăm Sóc " + payment.getBooking().getBookingCode();
        String extraData = "";

        // Chuỗi dữ liệu ký chuẩn MoMo API v2 (sắp xếp theo alphabet)
        // Ghép đúng 10 trường theo thứ tự bảng chữ cái cố định mà tài liệu MoMo v2 bắt
        // buộc
        String rawHash = "accessKey=" + momo.accessKey()
                + "&amount=" + amount
                + "&extraData=" + extraData
                + "&ipnUrl=" + momo.ipnUrl()
                + "&orderId=" + orderId
                + "&orderInfo=" + orderInfo
                + "&partnerCode=" + momo.partnerCode()
                + "&redirectUrl=" + momo.redirectUrl()
                + "&requestId=" + requestId
                + "&requestType=" + momo.requestType();

        String signature = PaymentCryptoUtils.hmacSHA256(momo.secretKey(), rawHash);

        // Đóng gói toàn bộ dữ liệu + signature vừa ký vào record DTO để chuyển thành
        // JSON
        MoMoCreateOrderRequest momoRequest = new MoMoCreateOrderRequest(
                momo.partnerCode(),
                requestId,
                amount,
                orderId,
                orderInfo,
                momo.redirectUrl(),
                momo.ipnUrl(),
                momo.requestType(),
                extraData,
                paymentProperties.qrExpireMinutes(),
                "vi",
                signature);

        try {
            MoMoCreateOrderResponse momoResponse = restClient.post()
                    .uri(momo.endpoint()) // Tạo HTTP POST
                    .contentType(MediaType.APPLICATION_JSON) // Khai báo header
                    .body(momoRequest) // Đặt cục JSON vào thân request.
                    .retrieve() // Gửi đi và tự động ép JSON phản hồi của MoMo sang đối tượng
                    // MoMoCreateOrderResponse
                    .body(MoMoCreateOrderResponse.class);

            if (momoResponse != null && momoResponse.resultCode() != null && momoResponse.resultCode() == 0) {
                return momoResponse.payUrl();
            }
            String errMsg = momoResponse != null ? momoResponse.message() : "Empty response from MoMo";
            throw new BadRequestException("Khởi tạo giao dịch MoMo Sandbox thất bại: " + errMsg);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Không thể kết nối tới cổng thanh toán MoMo Sandbox: " + ex.getMessage());
        }
    }

    // Ghép chuỗi dữ liệu chuẩn để kiểm tra chữ ký khi MoMo gọi ngược về
    // (momo-return và momo-ipn)
    private String buildMoMoCallbackRawHash(
            String amount,
            String extraData,
            String message,
            String orderId,
            String orderInfo,
            String orderType,
            String partnerCode,
            String payType,
            String requestId,
            String responseTime,
            String resultCode,
            String transId
    ) {
        return "accessKey=" + paymentProperties.momo().accessKey()
                + "&amount=" + amount
                + "&extraData=" + extraData
                + "&message=" + message
                + "&orderId=" + orderId
                + "&orderInfo=" + orderInfo
                + "&orderType=" + orderType
                + "&partnerCode=" + partnerCode
                + "&payType=" + payType
                + "&requestId=" + requestId
                + "&responseTime=" + responseTime
                + "&resultCode=" + resultCode
                + "&transId=" + transId;
    }
}
