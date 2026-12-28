package canteen_backend;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DbPingController {

    private final JdbcTemplate jdbcTemplate;

    public DbPingController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/db-ping")
    public String dbPing() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM set_meal", Integer.class);
        return "set_meal 表有 " + count + " 条记录";
    }
}