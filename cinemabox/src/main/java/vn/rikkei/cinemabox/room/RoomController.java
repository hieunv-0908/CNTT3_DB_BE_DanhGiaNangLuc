package vn.rikkei.cinemabox.room;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {
    private RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomResponse> getRoom(@PathVariable Long id) {
        RoomResponse roomResponse = roomService.getRoom(id);
        return ResponseEntity.ok(roomResponse);
    }
}

//
//4.1.4. Xem một phòng chiếu – GET /api/rooms/{id}
//        • Làm endpoint theo đúng cách tổ chức của API mẫu: controller, service, DTO
//RoomResponse gồm đúng 4 trường dưới đây. showtimeCount là tổng số suất chiếu
//của phòng (mọi thời điểm), phòng chưa có suất nào thì bằng 0.
//GET /api/rooms/4   ->  200
//        { "id": 4, "name": "Phòng IMAX", "totalSeats": 150, "showtimeCount": 4 }
//        • Đếm bằng truy vấn trong cơ sở dữ liệu, không tải toàn bộ suất chiếu lên rồi đếm
//trong Java.
//        • id không tồn tại: trả 404, body đúng định dạng lỗi chung với error là NOT_FOUND