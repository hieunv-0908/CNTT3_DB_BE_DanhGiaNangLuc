package vn.rikkei.cinemabox.room;

import vn.rikkei.cinemabox.showtime.Room;

public record RoomResponse(
        Long id,
        String name,
        Integer totalSeats,
        long showtimeCount) {

    public static RoomResponse from(Room room, long showtimeCount) {
        return new RoomResponse(room.getId(), room.getName(), room.getTotalSeats(), showtimeCount);
    }
}
