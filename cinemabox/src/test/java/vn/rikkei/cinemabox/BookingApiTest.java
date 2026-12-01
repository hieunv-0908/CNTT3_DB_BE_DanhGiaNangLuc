package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void datVeThanhCong_standardVaGiamGiaGold20PhanTram() throws Exception {
        // Showtime 9: price = 80000, availableSeats = 100. Customer 2 = STANDARD
        int seatsBefore = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        String stdReq = """
                { "customerId": 2, "showtimeId": 9, "quantity": 2 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stdReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        assertEquals(seatsBefore - 2, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        // Customer 1 = GOLD, showtime 9 price 80000, qty 3 -> 240000 * 0.8 = 192000
        String goldReq = """
                { "customerId": 1, "showtimeId": 9, "quantity": 3 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(goldReq))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(192000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertEquals(seatsBefore - 5, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());
    }

    @Test
    void datDungBangSoGheConLaiVaVuotSoGhe_traVe409() throws Exception {
        // Showtime 7: availableSeats = 8, price = 90000
        String exactReq = """
                { "customerId": 2, "showtimeId": 7, "quantity": 6 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(exactReq))
                .andExpect(status().isCreated());

        String remainingReq = """
                { "customerId": 2, "showtimeId": 7, "quantity": 2 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(remainingReq))
                .andExpect(status().isCreated());

        assertEquals(0, showtimeRepository.findById(7L).orElseThrow().getAvailableSeats());

        long countBefore = bookingRepository.count();
        String overReq = """
                { "customerId": 2, "showtimeId": 7, "quantity": 1 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overReq))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(0, showtimeRepository.findById(7L).orElseThrow().getAvailableSeats());
        assertEquals(countBefore, bookingRepository.count());
    }

    @Test
    void thanhToanBiTuChoi_traVe402VaHoanTacDuLieu() throws Exception {
        // Showtime 14: price = 250000, availableSeats = 40. Customer 2 (STANDARD), qty = 5 -> 1,250,000 > 1,000,000
        Showtime before = showtimeRepository.findById(14L).orElseThrow();
        int seatsBefore = before.getAvailableSeats();
        long bookingsBefore = bookingRepository.count();

        String failReq = """
                { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failReq))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        Showtime after = showtimeRepository.findById(14L).orElseThrow();
        assertEquals(seatsBefore, after.getAvailableSeats());
        assertEquals(bookingsBefore, bookingRepository.count());
    }

    @Test
    void duLieuDatVeSaiHoacKhongTonTai() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 7 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 9999, "showtimeId": 9, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9999, "quantity": 1 }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void huyVeConfirmedTraGhe_vaHuyLaiLan2TraVe409InvalidState() throws Exception {
        int seatsBefore = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        String createRes = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": 2, "showtimeId": 9, "quantity": 3 }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode node = objectMapper.readTree(createRes);
        long bookingId = node.get("id").asLong();
        assertEquals(seatsBefore - 3, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(seatsBefore, showtimeRepository.findById(9L).orElseThrow().getAvailableSeats());

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        mvc.perform(post("/api/bookings/99999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void rangBuocDbChanAvailableSeatsAm() {
        assertThrows(Exception.class,
                () -> jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = 9"));
    }
}
