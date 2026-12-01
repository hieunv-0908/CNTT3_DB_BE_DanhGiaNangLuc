package vn.rikkei.cinemabox.room;

import org.springframework.stereotype.Service;

@Service
public class RoomService {
    private RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    public RoomResponse getRoom(Long id) {
        return roomRepository.findById(id).map(room -> {
            RoomResponse roomResponse = new RoomResponse();
            roomResponse.setId(room.getId());
            roomResponse.setName(room.getName());
            roomResponse.setTotalSeats(room.getTotalSeats());
            roomResponse.setShowtimeCount(room.getShowtimes().size());
            return roomResponse;
        }).orElseThrow(() -> new RuntimeException("Room not found"));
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
//