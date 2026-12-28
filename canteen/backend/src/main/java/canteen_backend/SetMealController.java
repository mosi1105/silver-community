package canteen_backend;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/setmeals")
public class SetMealController {

    private static final RowMapper<SetMeal> ROW_MAPPER = (rs, rowNum) -> new SetMeal(
            rs.getString("set_meal_id"),
            rs.getString("set_name"),
            rs.getString("meal_type"),
            rs.getString("content"),
            rs.getBigDecimal("price"),
            rs.getString("serving_time"),
            rs.getObject("daily_limit", Integer.class),
            rs.getString("allergen"),
            rs.getString("diet_tag"),
            rs.getString("status")
    );

    private final JdbcTemplate jdbcTemplate;

    public SetMealController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public List<SetMeal> list(
            @RequestParam(value = "mealType", required = false) String mealType) {

        String sql = """
                SELECT set_meal_id, set_name, meal_type, content, price,
                       serving_time, daily_limit, allergen, diet_tag, status
                FROM set_meal
                WHERE status = '上架'
                """;

        if (mealType != null && !mealType.isBlank()) {
            return jdbcTemplate.query(
                    sql + " AND meal_type = ? ORDER BY price", ROW_MAPPER, mealType);
        }
        return jdbcTemplate.query(sql + " ORDER BY meal_type, price", ROW_MAPPER);
    }
}