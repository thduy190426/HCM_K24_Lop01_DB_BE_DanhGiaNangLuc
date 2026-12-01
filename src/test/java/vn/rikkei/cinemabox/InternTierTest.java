package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;

@SpringBootTest
@AutoConfigureMockMvc
class InternTierTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RoomRepository roomRepository;

    private String readSql(String relativePath) throws Exception {
        String raw = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return raw.lines()
                .filter(line -> !line.trim().startsWith("--"))
                .reduce((a, b) -> a + "\n" + b)
                .orElse("")
                .trim();
    }

    @Test
    void i1PhimThang11() throws Exception {
        String sql = readSql("sql/intern/i1_phim_thang_11.sql");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("TITLE", "GENRE", "RELEASE_DATE");
        assertThat(rows.get(0).get("TITLE")).isEqualTo("Chú Mèo Phi Hành Gia");
        assertThat(rows.get(1).get("TITLE")).isEqualTo("Biệt Đội Sấm Sét");
        assertThat(rows.get(2).get("TITLE")).isEqualTo("Ngôi Nhà Trong Sương");
    }

    @Test
    void i2SuatBuoiToi() throws Exception {
        String sql = readSql("sql/intern/i2_suat_buoi_toi.sql");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);

        assertThat(rows).hasSize(6);
        assertThat(rows.get(0).keySet())
                .containsExactlyInAnyOrder("TITLE", "ROOM_NAME", "START_TIME", "AVAILABLE_SEATS");
        assertThat(rows).allSatisfy(row ->
                assertThat(((Number) row.get("AVAILABLE_SEATS")).intValue()).isGreaterThanOrEqualTo(1));
    }

    @Test
    void i3VeKhachGold() throws Exception {
        String sql = readSql("sql/intern/i3_ve_khach_gold.sql");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);

        assertThat(rows).hasSize(6);
        assertThat(rows.get(0).keySet())
                .containsExactlyInAnyOrder("BOOKING_ID", "FULL_NAME", "TITLE", "TOTAL_AMOUNT");
        assertThat(((Number) rows.get(0).get("BOOKING_ID")).longValue()).isEqualTo(11L);
        assertThat(((Number) rows.get(0).get("TOTAL_AMOUNT")).longValue()).isEqualTo(540000L);
    }

    @Test
    void getRoomById_coSuatChieu() throws Exception {
        mvc.perform(get("/api/rooms/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Phòng IMAX"))
                .andExpect(jsonPath("$.totalSeats").value(150))
                .andExpect(jsonPath("$.showtimeCount").value(4));
    }

    @Test
    @Transactional
    void getRoomById_chuaCoSuatChieu_traVe0() throws Exception {
        Room room = new Room();
        room.setName("Phòng Trống Test");
        room.setTotalSeats(50);
        room = roomRepository.saveAndFlush(room);

        mvc.perform(get("/api/rooms/" + room.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(room.getId()))
                .andExpect(jsonPath("$.name").value("Phòng Trống Test"))
                .andExpect(jsonPath("$.totalSeats").value(50))
                .andExpect(jsonPath("$.showtimeCount").value(0));
    }

    @Test
    void getRoomById_khongTonTai_tra404() throws Exception {
        mvc.perform(get("/api/rooms/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/rooms/9999"));
    }
}
