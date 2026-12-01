package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class FresherTierTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String readSql(String relativePath) throws Exception {
        String raw = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return raw.lines()
                .filter(line -> !line.trim().startsWith("--"))
                .reduce((a, b) -> a + "\n" + b)
                .orElse("")
                .trim();
    }

    @Test
    void f1CreateTableEmployees_vaKiemTraRangBuoc() throws Exception {
        String ddl = readSql("sql/fresher/f1_employees.sql");
        jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        try {
            jdbcTemplate.execute(ddl);

            jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, NULL, ?)",
                    "Nguyễn Văn A", "nv.a@cinemabox.vn", "CASHIER", 4000000L);

            Map<String, Object> saved = jdbcTemplate.queryForMap(
                    "SELECT room_id, hired_at FROM employees WHERE email = ?", "nv.a@cinemabox.vn");
            assertThat(saved.get("ROOM_ID")).isNull();
            assertThat(saved.get("HIRED_AT")).isNotNull();

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES (?, ?, ?, ?)",
                    "Sai Role", "role@cinemabox.vn", "DIRECTOR", 5000000L))
                    .isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES (?, ?, ?, ?)",
                    "Sai Luong", "luong@cinemabox.vn", "MANAGER", 3999999L))
                    .isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, salary) VALUES (?, ?, ?, ?)",
                    "Trung Email", "nv.a@cinemabox.vn", "TECHNICIAN", 6000000L))
                    .isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Sai Phong", "phong@cinemabox.vn", "CASHIER", 9999L, 5000000L))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        }
    }

    @Test
    @Transactional
    void f2VeTheoTheLoai() throws Exception {
        String sql = readSql("sql/fresher/f2_ve_theo_the_loai.sql");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);

        assertThat(rows).hasSize(5);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("GENRE", "SO_PHIM", "SO_VE");
        Map<String, Object> last = rows.get(rows.size() - 1);
        assertThat(last.get("GENRE")).isEqualTo("COMEDY");
        assertThat(((Number) last.get("SO_PHIM")).longValue()).isEqualTo(1L);
        assertThat(((Number) last.get("SO_VE")).longValue()).isEqualTo(1L);

        jdbcTemplate.update(
                "INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                "Phim Tài Liệu", "DOCUMENTARY", 90, "P", "2026-12-10");
        List<Map<String, Object>> afterInsert = jdbcTemplate.queryForList(sql);
        assertThat(afterInsert).hasSize(6);
        Map<String, Object> docRow = afterInsert.get(afterInsert.size() - 1);
        assertThat(docRow.get("GENRE")).isEqualTo("DOCUMENTARY");
        assertThat(((Number) docRow.get("SO_PHIM")).longValue()).isEqualTo(1L);
        assertThat(((Number) docRow.get("SO_VE")).longValue()).isEqualTo(0L);
    }

    @Test
    void f3KhachMuaNhieu() throws Exception {
        String sql = readSql("sql/fresher/f3_khach_mua_nhieu.sql");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("FULL_NAME", "EMAIL", "TONG_VE");
        assertThat(rows.get(0).get("EMAIL")).isEqualTo("binh.tran@example.com");
        assertThat(((Number) rows.get(0).get("TONG_VE")).longValue()).isEqualTo(8L);
        assertThat(rows.get(1).get("EMAIL")).isEqualTo("duc.hoang@example.com");
        assertThat(rows.get(2).get("EMAIL")).isEqualTo("ha.vu@example.com");
    }

    @Test
    @Transactional
    void postCustomer_hopLe_tra201() throws Exception {
        String body = """
                {
                  "fullName": "  Trần Thị Thu  ",
                  "email": "thu.tran@example.com",
                  "phone": "0912345678"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void postCustomer_duLieuSai_tra400ValidationFailed() throws Exception {
        String body = """
                {
                  "fullName": " A ",
                  "email": "khong-hop-le",
                  "phone": "12345",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(4));
    }

    @Test
    void postCustomer_trungEmail_tra409Conflict() throws Exception {
        String body = """
                {
                  "fullName": "Nguyễn Văn An",
                  "email": "an.nguyen@example.com"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void postCustomer_jsonLoi_tra400BadRequest() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void getCustomerById_va_khongTonTai() throws Exception {
        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void getCustomers_phanTrang_va_loiThamSo() throws Exception {
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers?page=5&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(8));

        mvc.perform(get("/api/customers?page=-1&size=8"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=0&size=31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
