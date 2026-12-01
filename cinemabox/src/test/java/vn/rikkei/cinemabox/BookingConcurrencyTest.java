package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingResponse;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.movie.Movie;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingConcurrencyTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    private Showtime createTestShowtime(long price, int seats) {
        Movie movie = movieRepository.findById(1L).orElseThrow();
        Room room = roomRepository.findById(1L).orElseThrow();
        Showtime s = new Showtime();
        s.setMovie(movie);
        s.setRoom(room);
        s.setStartTime(LocalDateTime.of(2026, 12, 20, 20, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.saveAndFlush(s);
    }

    @Test
    void nhieuLuongCungDatMotSuat_khongBanVuotVaKhongTuChoiNham() throws Exception {
        int initialSeats = 10;
        Showtime showtime = createTestShowtime(100_000L, initialSeats);
        long bookingsBefore = bookingRepository.count();

        int threadCount = 15;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ResponseEntity<String>>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return restTemplate.postForEntity(
                        "/api/bookings",
                        new CreateBookingRequest(2L, showtime.getId(), 2),
                        String.class);
            }));
        }

        ready.await();
        start.countDown();

        int successCount = 0;
        int notEnoughCount = 0;
        for (Future<ResponseEntity<String>> f : futures) {
            int code = f.get().getStatusCode().value();
            if (code == 201) {
                successCount++;
            } else if (code == 409) {
                notEnoughCount++;
            } else {
                throw new AssertionError("Mã trạng thái không mong đợi: " + code + " body=" + f.get().getBody());
            }
        }
        pool.shutdown();

        assertEquals(5, successCount);
        assertEquals(10, notEnoughCount);

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(0, after.getAvailableSeats());

        List<Booking> newConfirmed = bookingRepository.findAll().stream()
                .filter(b -> b.getId() > bookingsBefore && "CONFIRMED".equals(b.getStatus()))
                .toList();
        int totalBooked = newConfirmed.stream().mapToInt(Booking::getQuantity).sum();
        assertEquals(initialSeats, after.getAvailableSeats() + totalBooked);
        newConfirmed.forEach(b -> assertNotNull(b.getPaymentRef()));
    }

    @Test
    void nhieuLuongDatHaiSuatDongThoi_caHaiSuatDeuKhopSoGhe() throws Exception {
        Showtime s1 = createTestShowtime(90_000L, 8);
        Showtime s2 = createTestShowtime(95_000L, 6);

        int threadsPerShowtime = 8;
        int totalThreads = threadsPerShowtime * 2;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Map.Entry<Long, Integer>>> futures = new ArrayList<>();

        for (int i = 0; i < totalThreads; i++) {
            final long targetShowtimeId = (i % 2 == 0) ? s1.getId() : s2.getId();
            futures.add(pool.submit((Callable<Map.Entry<Long, Integer>>) () -> {
                ready.countDown();
                start.await();
                ResponseEntity<String> res = restTemplate.postForEntity(
                        "/api/bookings",
                        new CreateBookingRequest(2L, targetShowtimeId, 2),
                        String.class);
                return Map.entry(targetShowtimeId, res.getStatusCode().value());
            }));
        }

        ready.await();
        start.countDown();

        int s1Success = 0;
        int s2Success = 0;
        for (Future<Map.Entry<Long, Integer>> f : futures) {
            Map.Entry<Long, Integer> entry = f.get();
            assertTrue(entry.getValue() == 201 || entry.getValue() == 409);
            if (entry.getValue() == 201) {
                if (entry.getKey().equals(s1.getId())) {
                    s1Success++;
                } else {
                    s2Success++;
                }
            }
        }
        pool.shutdown();

        assertEquals(4, s1Success);
        assertEquals(3, s2Success);
        assertEquals(0, showtimeRepository.findById(s1.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, showtimeRepository.findById(s2.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void dongThoiLanThanhToanLoi_requestHopLeVanDatDuocVaDuLieuDung() throws Exception {
        // Price = 250,000, seats = 8
        // 4 valid requests (qty=2 => 500,000 <= 1,000,000) + 4 failing requests (qty=5 => 1,250,000 > 1,000,000)
        int initialSeats = 8;
        Showtime showtime = createTestShowtime(250_000L, initialSeats);

        int totalThreads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> validFutures = new ArrayList<>();
        List<Future<Integer>> failFutures = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            // Submit failing payment requests first to test lock + rollback behavior
            failFutures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                ResponseEntity<String> res = restTemplate.postForEntity(
                        "/api/bookings",
                        new CreateBookingRequest(2L, showtime.getId(), 5),
                        String.class);
                return res.getStatusCode().value();
            }));
            validFutures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                ResponseEntity<BookingResponse> res = restTemplate.postForEntity(
                        "/api/bookings",
                        new CreateBookingRequest(2L, showtime.getId(), 2),
                        BookingResponse.class);
                return res.getStatusCode().value();
            }));
        }

        ready.await();
        start.countDown();

        for (Future<Integer> f : validFutures) {
            assertEquals(201, f.get(), "Request hợp lệ phải đặt được khi ghế không bị giữ sai bởi giao dịch thanh toán lỗi");
        }
        for (Future<Integer> f : failFutures) {
            int status = f.get();
            assertTrue(status == 402 || status == 409, "Request vượt hạn mức chỉ có thể trả 402 hoặc 409, nhận được: " + status);
        }
        pool.shutdown();

        Showtime after = showtimeRepository.findById(showtime.getId()).orElseThrow();
        assertEquals(0, after.getAvailableSeats());

        List<Booking> showtimeBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getShowtime().getId().equals(showtime.getId()) && "CONFIRMED".equals(b.getStatus()))
                .toList();
        assertEquals(4, showtimeBookings.size());
        assertEquals(initialSeats, showtimeBookings.stream().mapToInt(Booking::getQuantity).sum());
        showtimeBookings.forEach(b -> assertNotNull(b.getPaymentRef()));
    }
}
