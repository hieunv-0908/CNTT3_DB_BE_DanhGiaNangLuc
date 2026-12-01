package vn.rikkei.cinemabox.room;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
@Transactional(readOnly = true)
public class RoomService {

    private final RoomRepository roomRepository;
    private final ShowtimeRepository showtimeRepository;

    public RoomService(RoomRepository roomRepository, ShowtimeRepository showtimeRepository) {
        this.roomRepository = roomRepository;
        this.showtimeRepository = showtimeRepository;
    }

    public RoomResponse getRoom(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phòng chiếu id=" + id));
        long showtimeCount = showtimeRepository.countByRoomId(id);
        return RoomResponse.from(room, showtimeCount);
    }
}
