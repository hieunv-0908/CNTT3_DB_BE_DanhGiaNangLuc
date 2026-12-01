package vn.rikkei.cinemabox.room;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import vn.rikkei.cinemabox.showtime.Room;

@Repository
public class RoomRepository extends JpaRepository<Room, Long> {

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
//