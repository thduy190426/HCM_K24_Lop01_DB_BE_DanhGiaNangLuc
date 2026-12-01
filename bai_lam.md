# Bài làm CinemaBox – Database + Backend

Họ tên: Trần Hoàng Duy
Mã sinh viên: PTIT-HCM-047
Lớp: CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Chọn cơ chế khóa bi quan (**Pessimistic Lock**, `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên `ShowtimeRepository.findByIdForUpdate`) kết hợp `@Transactional` và ràng buộc mức CSDL `CONSTRAINT chk_showtimes_available_seats CHECK (available_seats >= 0)` trong `schema.sql`. Khi nhiều request đặt vé cùng lúc vào một suất chiếu, câu lệnh `SELECT ... FOR UPDATE` tuần tự hóa quyền đọc/trừ ghế trên đúng bản ghi suất chiếu đó nên không xảy ra lost update, không bị trượt request hợp lệ như Optimistic Lock khi tranh chấp cao, và bảo đảm `available_seats` không bao giờ âm. Đã kiểm chứng bằng test đa luồng `datVeDongThoi_lanThanhToanThatBai_duLieuVaMaTraVeDung()` với 10 luồng chạy đồng thời qua `ExecutorService` và `CountDownLatch`.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ luồng đặt vé trong `BookingService.create(...)` nằm trong một `@Transactional`. Khi `PaymentGateway.charge(...)` ném `PaymentFailedException` (một `RuntimeException`), Spring tự động rollback toàn bộ transaction, giúp `available_seats` của suất chiếu giữ nguyên như ban đầu và không lưu bản ghi `Booking` nào ở trạng thái `CONFIRMED`; đồng thời `GlobalExceptionHandler` bắt `PaymentFailedException` và trả về HTTP `402 PAYMENT_FAILED` đúng cấu trúc `ApiError`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- `InternTierTest`:
  - `i1PhimThang11()`: kiểm tra truy vấn phim khởi chiếu tháng 11/2026 (`sql/intern/i1_phim_thang_11.sql`).
  - `i2SuatBuoiToi()`: kiểm tra truy vấn suất chiếu 18:00:00–23:59:59 còn ghế (`sql/intern/i2_suat_buoi_toi.sql`).
  - `i3VeKhachGold()`: kiểm tra truy vấn vé `CONFIRMED` của khách `GOLD` (`sql/intern/i3_ve_khach_gold.sql`).
  - `getRoomById_coSuatChieu()`, `getRoomById_chuaCoSuatChieu_traVe0()`, `getRoomById_khongTonTai_tra404()`: kiểm tra `GET /api/rooms/{id}` đủ các nhánh 200 (có suất / 0 suất) và 404.
- `FresherTierTest`:
  - `f1CreateTableEmployees_vaKiemTraRangBuoc()`: kiểm tra tạo bảng `employees` và xác nhận DB chặn dữ liệu sai (`role`, `salary`, trùng `email`, `room_id` không tồn tại) cũng như giá trị mặc định `hired_at`.
  - `f2VeTheoTheLoai()`, `f3KhachMuaNhieu()`: kiểm tra thống kê theo thể loại (gồm thể loại 0 vé) và khách mua từ 6 vé `CONFIRMED` trở lên.
  - `postCustomer_hopLe_tra201()`, `postCustomer_duLieuSai_tra400ValidationFailed()`, `postCustomer_trungEmail_tra409Conflict()`, `postCustomer_jsonLoi_tra400BadRequest()`, `getCustomerById_va_khongTonTai()`, `getCustomers_phanTrang_va_loiThamSo()`: kiểm tra đầy đủ API khách hàng (`POST`, `GET /{id}`, phân trang, validation, 409, 400).
- `JuniorTierTest`:
  - `datVeThanhCong_standardVaGold()`: kiểm tra đặt vé thành công `201`, tính tiền thường và giảm 20% khách `GOLD`, trừ ghế.
  - `datVe_validation_notFound_va_khongDuGhe()`: kiểm tra `400 VALIDATION_FAILED`, `404 NOT_FOUND`, `409 NOT_ENOUGH_SEATS`.
  - `datVe_thanhToanBiTuChoi_hoanTacDuLieu()`: kiểm tra thanh toán vượt hạn mức trả `402 PAYMENT_FAILED` và hoàn tác `available_seats`, không tạo booking.
  - `huyVe_thanhCong_va_loiTrangThai()`: kiểm tra `POST /api/bookings/{id}/cancel` trả ghế, chuyển `CANCELLED`, huỷ lại báo `409 INVALID_STATE`, không tồn tại báo `404`.
  - `dbCheckConstraint_chanAvailableSeatsAm()`: kiểm tra ràng buộc DB `CHECK (available_seats >= 0)`.
  - `datVeDongThoi_lanThanhToanThatBai_duLieuVaMaTraVeDung()`: kiểm tra 10 luồng đặt vé đồng thời (6 luồng hợp lệ vượt tổng số ghế + 4 luồng thanh toán lỗi), xác nhận không bán vượt ghế, tổng vé `CONFIRMED` khớp số ghế đã trừ và có đủ `payment_ref`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách chống bán vượt ghế khi nhiều người đặt vé cùng lúc trên H2 có `FakePaymentGateway` trễ 80ms | Đề xuất 2 phương án: `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) trong `@Transactional` hoặc trừ ghế atomic ngoài lock rồi bù trừ | Giữ `PESSIMISTIC_WRITE` vì khi có request thanh toán lỗi xen kẽ, khóa bi quan đảm bảo request hợp lệ đến sau vẫn đặt được vé thay vì bị từ chối nhầm `409`; đã kiểm chứng bằng test 10 luồng đồng thời `datVeDongThoi_lanThanhToanThatBai_duLieuVaMaTraVeDung()`. |
| 2 | Cách hoàn tác dữ liệu khi `PaymentGateway` từ chối thanh toán và trả đúng `402 PAYMENT_FAILED` | Đặt bước trừ ghế, gọi `charge()` và lưu `Booking` trong cùng `@Transactional`, bắt `PaymentFailedException` ở `@RestControllerAdvice` trả `402` | Giữ nguyên vì `PaymentFailedException` là `RuntimeException` nên Spring rollback sạch cả `showtimes` và `bookings`; đã kiểm chứng bằng `datVe_thanhToanBiTuChoi_hoanTacDuLieu()`. |
| 3 | Cách viết test đồng thời với `MockMvc` trong JUnit 5 để không bị lỗi transaction chưa commit | Bỏ `@Transactional` trên hàm test đồng thời, tạo suất chiếu bằng `saveAndFlush` và dọn dữ liệu trong `finally` | Giữ và chỉnh lại điều kiện assert cho trường hợp thứ tự luồng thay đổi (luồng `qty=5` đến sau khi hết ghế sẽ nhận `409` thay vì `402`), chạy xanh ổn định toàn bộ `./gradlew.bat test`. |
