package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class JuniorTierTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void datVeThanhCong_standardVaGold() throws Exception {
        int beforeSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();

        String standardBody = """
                { "customerId": 2, "showtimeId": 9, "quantity": 2 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(standardBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty());

        String goldBody = """
                { "customerId": 1, "showtimeId": 9, "quantity": 2 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(goldBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(128000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        int afterSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        assertThat(afterSeats).isEqualTo(beforeSeats - 4);
    }

    @Test
    void datVe_validation_notFound_va_khongDuGhe() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":7}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":9999,\"showtimeId\":9,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":10,\"quantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
    }

    @Test
    void datVe_thanhToanBiTuChoi_hoanTacDuLieu() throws Exception {
        int beforeSeats = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long beforeBookingCount = bookingRepository.count();

        String body = """
                { "customerId": 2, "showtimeId": 14, "quantity": 5 }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        int afterSeats = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long afterBookingCount = bookingRepository.count();
        assertThat(afterSeats).isEqualTo(beforeSeats);
        assertThat(afterBookingCount).isEqualTo(beforeBookingCount);
    }

    @Test
    @Transactional
    void huyVe_thanhCong_va_loiTrangThai() throws Exception {
        int beforeSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();

        MvcResult result = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        long bookingId = json.get("id").asLong();
        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(beforeSeats - 3);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(beforeSeats);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        mvc.perform(post("/api/bookings/99999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @Transactional
    void dbCheckConstraint_chanAvailableSeatsAm() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE showtimes SET available_seats = -1 WHERE id = 10"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void datVeDongThoi_lanThanhToanThatBai_duLieuVaMaTraVeDung() throws Exception {
        Showtime showtime = new Showtime();
        showtime.setMovie(movieRepository.findById(1L).orElseThrow());
        showtime.setRoom(roomRepository.findById(1L).orElseThrow());
        showtime.setStartTime(LocalDateTime.of(2026, 12, 20, 20, 0));
        showtime.setPrice(250000L);
        showtime.setAvailableSeats(10);
        showtime = showtimeRepository.saveAndFlush(showtime);
        Long showtimeId = showtime.getId();

        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch ready = new CountDownLatch(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < 6; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    String body = "{\"customerId\":2,\"showtimeId\":" + showtimeId + ",\"quantity\":2}";
                    return mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }

            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    String body = "{\"customerId\":2,\"showtimeId\":" + showtimeId + ",\"quantity\":5}";
                    return mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn()
                            .getResponse()
                            .getStatus();
                }));
            }

            ready.await();
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }

            long createdCount = statuses.stream().filter(s -> s == 201).count();
            long notEnoughCount = statuses.stream().filter(s -> s == 409).count();
            long paymentFailedCount = statuses.stream().filter(s -> s == 402).count();

            assertThat(createdCount).isEqualTo(5);
            assertThat(notEnoughCount).isGreaterThanOrEqualTo(1);
            assertThat(createdCount + notEnoughCount + paymentFailedCount).isEqualTo(10);

            Showtime updated = showtimeRepository.findById(showtimeId).orElseThrow();
            assertThat(updated.getAvailableSeats()).isZero();

            Integer soldTickets = jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                    Integer.class,
                    showtimeId);
            Integer missingPaymentRef = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' AND payment_ref IS NULL",
                    Integer.class,
                    showtimeId);

            assertThat(soldTickets).isEqualTo(10);
            assertThat(missingPaymentRef).isZero();
        } finally {
            pool.shutdownNow();
            jdbcTemplate.update("DELETE FROM bookings WHERE showtime_id = ?", showtimeId);
            jdbcTemplate.update("DELETE FROM showtimes WHERE id = ?", showtimeId);
        }
    }
}
