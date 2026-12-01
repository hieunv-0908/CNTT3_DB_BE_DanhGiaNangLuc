# Bài làm CinemaBox – Database + Backend

Họ tên: Nguyễn Văn Hiếu
Mã sinh viên: B24DTCN222
Lớp: CNTT3

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/rooms/{id}
- [x] F1  - [x] F2  - [x] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): Trước mốc 1 đã làm I1, I2, I3, F1, F2, F3 và khung Endpoint GET /api/rooms/{id}; sang Pha 2 tiếp tục sửa hoàn thiện và hoàn thành API khách hàng cùng toàn bộ Mục 4.3.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Sử dụng cơ chế khoá theo từng `showtimeId` bằng `ConcurrentHashMap<Long, ReentrantLock>` (`fair = true`) ở `BookingService` bọc bên ngoài `TransactionTemplate`, kết hợp truy vấn khoá bi quan `PESSIMISTIC_WRITE` (`ShowtimeRepository.findByIdForUpdate`) và ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql`. Cách này tuần tự hoá các request cùng suất chiếu mà không giữ JDBC connection khi chờ (tránh lỗi `LOCK_TIMEOUT` trên H2), đồng thời các suất chiếu khác nhau vẫn chạy song song và không xảy ra tình trạng từ chối nhầm `409` khi có giao dịch đang thanh toán lỗi. Đã kiểm chứng bằng 3 test đa luồng trong `BookingConcurrencyTest` (15 luồng đặt 1 suất, nhiều luồng đặt 2 suất song song, và 8 luồng đặt đồng thời lẫn các request thanh toán bị từ chối).

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ bước kiểm tra ghế, trừ `availableSeats` trên `Showtime`, gọi `PaymentGateway.charge(customerId, totalAmount)` và lưu `Booking` được thực thi bên trong cùng một giao dịch `TransactionTemplate` (trong vùng khoá `ReentrantLock` của `showtimeId`). Khi cổng thanh toán từ chối và ném `PaymentFailedException` (ngoại lệ `RuntimeException`), `TransactionTemplate` tự động rollback toàn bộ thay đổi trong cơ sở dữ liệu trước khi nhả khoá cho luồng tiếp theo (số ghế giữ nguyên, không có bản ghi `Booking` nào được lưu), sau đó `GlobalExceptionHandler` trả về HTTP `402 PAYMENT_FAILED`. Đã kiểm chứng bằng test `thanhToanBiTuChoi_traVe402VaHoanTacDuLieu` trong `BookingApiTest`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- `RoomAndCustomerApiTest`:
  - `xemPhongCoSuatChieu_traVeDung4Truong`: kiểm tra `GET /api/rooms/4` trả `200`, đủ 4 trường DTO và `showtimeCount = 4`.
  - `xemPhongChuaCoSuatChieu_traVeShowtimeCountBang0`: kiểm tra phòng chưa có suất chiếu trả `showtimeCount = 0`.
  - `xemPhongKhongTonTai_traVe404NotFound`: kiểm tra phòng không tồn tại trả `404 NOT_FOUND`.
  - `taoKhachHangHopLe_macDinhStandardVaDocLaiDuoc`: kiểm tra `POST /api/customers` cắt khoảng trắng `fullName`, mặc định `STANDARD`, trả `201`, đọc lại bằng `GET /api/customers/{id}`, và trùng email trả `409 CONFLICT`.
  - `xemKhachHangKhongTonTai_traVe404`: kiểm tra `GET /api/customers/99999` trả `404 NOT_FOUND`.
  - `danhSachKhachHangPhanTrangVaSapXepTheoEmail`: kiểm tra `GET /api/customers` mặc định `page=0, size=8`, sắp xếp theo `email` tăng dần và trang vượt quá trả `content` rỗng với `200`.
  - `duLieuKhachHangSai_traVe400ValidationFailedVaDetails`: kiểm tra vi phạm `fullName`, `email`, `phone`, `memberLevel` trả `400 VALIDATION_FAILED` kèm `details` đúng tên trường.
  - `jsonHongHoacThamSoPhanTrangSai_traVe400BadRequest`: kiểm tra JSON lỗi và `page`/`size` sai kiểu hoặc ngoài phạm vi trả `400 BAD_REQUEST`.
- `BookingApiTest`:
  - `datVeThanhCong_standardVaGiamGiaGold20PhanTram`: kiểm tra đặt vé `STANDARD` nguyên giá và `GOLD` giảm 20%, trả `201`, trừ đúng `available_seats`.
  - `datDungBangSoGheConLaiVaVuotSoGhe_traVe409`: kiểm tra đặt hết đúng số ghế còn lại thành công, vượt số ghế trả `409 NOT_ENOUGH_SEATS` và không đổi DB.
  - `thanhToanBiTuChoi_traVe402VaHoanTacDuLieu`: kiểm tra tổng tiền > 1.000.000 bị từ chối trả `402 PAYMENT_FAILED`, hoàn tác số ghế và không tạo vé.
  - `duLieuDatVeSaiHoacKhongTonTai`: kiểm tra `quantity` ngoài 1–6 trả `400 VALIDATION_FAILED`, khách hoặc suất chiếu không tồn tại trả `404 NOT_FOUND`.
  - `huyVeConfirmedTraGhe_vaHuyLaiLan2TraVe409InvalidState`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển `CANCELLED` và trả ghế; huỷ lại lần 2 trả `409 INVALID_STATE`; vé không tồn tại trả `404`.
  - `rangBuocDbChanAvailableSeatsAm`: kiểm tra câu SQL đặt `available_seats = -1` bị ràng buộc DB chặn.
- `BookingConcurrencyTest`:
  - `nhieuLuongCungDatMotSuat_khongBanVuotGhe`: 15 luồng cùng đặt 2 vé/lần vào suất có 10 ghế — đúng 5 giao dịch `201`, 10 giao dịch `409`, ghế còn `0`, mọi vé `CONFIRMED` có `paymentRef`.
  - `nhieuLuongDatHaiSuatDongThoi_caHaiSuatDeuKhopSoGhe`: nhiều luồng đặt song song vào 2 suất chiếu khác nhau — cả 2 suất bán đúng bằng số ghế, không vượt.
  - `dongThoiLanThanhToanLoi_requestHopLeVanDatDuocVaDuLieuDung`: 4 luồng hợp lệ lẫn 4 luồng vượt hạn mức thanh toán cùng lúc — cả 4 luồng hợp lệ đều trả `201`, các luồng lỗi trả `402` hoặc `409`, tổng vé `CONFIRMED` khớp số ghế đã trừ.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Phân tích thiết kế chống bán vượt ghế khi nhiều request đặt vé đồng thời kèm thanh toán chậm ~80ms và có giao dịch thanh toán lỗi. | Đưa ra 2 phương án: (A) trừ ghế trước rồi hoàn trả bằng transaction bù nếu thanh toán lỗi; (B) khoá theo `showtimeId` bằng `ReentrantLock` kết hợp `TransactionTemplate` và `PESSIMISTIC_WRITE`. | **Bỏ phương án A, giữ phương án B.** Phương án A làm request hợp lệ đến sau trong lúc chờ 80ms có thể bị `409` nhầm do ghế bị tạm giữ bởi request sắp thanh toán lỗi. Phương án B đảm bảo rollback trước khi request sau kiểm tra ghế và tránh giữ JDBC connection khi chờ lock. Đã kiểm chứng bằng test `dongThoiLanThanhToanLoi_requestHopLeVanDatDuocVaDuLieuDung` chạy xanh. |
| 2 | Cách cấu trúc API huỷ vé `POST /api/bookings/{id}/cancel`, ràng buộc DB chống âm ghế và xử lý lỗi `402`/`409`. | Gợi ý thêm `CHECK (available_seats >= 0)` vào `schema.sql`, tạo `NotEnoughSeatsException`, `InvalidStateException`, handler `PaymentFailedException` trong `GlobalExceptionHandler`, và dùng chung khoá `showtimeId` khi huỷ vé. | **Giữ giải pháp và bổ sung bước kiểm tra `findShowtimeIdById` trước khi vào lock.** Việc lấy `showtimeId` trước giúp thao tác huỷ vé đồng bộ trên cùng `ReentrantLock` với luồng đặt vé và trả `404` ngay nếu vé không tồn tại; kiểm chứng qua `BookingApiTest` (`huyVeConfirmedTraGhe_vaHuyLaiLan2TraVe409InvalidState`, `rangBuocDbChanAvailableSeatsAm`). |
| 3 | Sinh bộ JUnit 5 test cho API đặt vé, hoàn tác thanh toán lỗi và kịch bản đa luồng bằng `TestRestTemplate`. | Đề xuất 2 lớp test `BookingApiTest` (`MockMvc`) và `BookingConcurrencyTest` (`ExecutorService` + `CountDownLatch` + `TestRestTemplate` với `@SpringBootTest(RANDOM_PORT)`). | **Giữ cấu trúc, sửa cách tổ chức dữ liệu test.** Bổ sung `@DirtiesContext(AFTER_EACH_TEST_METHOD)` và hàm tạo suất chiếu riêng trong `BookingConcurrencyTest` để mỗi test độc lập hoàn toàn với dữ liệu mẫu; đã kiểm chứng bằng `./gradlew.bat clean test bootJar` chạy xanh toàn bộ 19 test. |
