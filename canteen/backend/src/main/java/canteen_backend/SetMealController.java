package canteen_backend;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/setmeals")
public class SetMealController {

    private static final Set<String> MEAL_TYPES = Set.of("早餐", "午餐", "晚餐");
    private static final Set<String> STATUSES = Set.of("上架", "下架");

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

    // 居民看菜单：只返回上架的套餐（原接口不动）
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

    // 4.1 套餐管理（一）：运营方看全部套餐（下架的也看得到）
    @GetMapping("/all")
    public List<SetMeal> listAll(
            @RequestParam(value = "mealType", required = false) String mealType) {

        String sql = """
                SELECT set_meal_id, set_name, meal_type, content, price,
                       serving_time, daily_limit, allergen, diet_tag, status
                FROM set_meal
                """;

        if (mealType != null && !mealType.isBlank()) {
            return jdbcTemplate.query(
                    sql + " WHERE meal_type = ? ORDER BY set_meal_id", ROW_MAPPER, mealType);
        }
        return jdbcTemplate.query(sql + " ORDER BY set_meal_id", ROW_MAPPER);
    }

    // 4.1 套餐管理（二）：新增套餐，套餐编号自动生成
    @PostMapping
    public SetMeal create(@RequestBody SetMealRequest req) {
        SetMeal s = normalized(req);
        String id = nextId(s.mealType());
        jdbcTemplate.update("""
                INSERT INTO set_meal
                    (set_meal_id, set_name, meal_type, content, price,
                     serving_time, daily_limit, allergen, diet_tag, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, '上架')
                """, id, s.setName(), s.mealType(), s.content(), s.price(),
                s.servingTime(), s.dailyLimit(), s.allergen(), s.dietTag());
        return getOne(id);
    }

    // 4.1 套餐管理（三）：修改套餐信息（状态改用下面的上下架接口）
    @PutMapping("/{id}")
    public SetMeal update(@PathVariable("id") String id, @RequestBody SetMealRequest req) {
        getOne(id);
        SetMeal s = normalized(req);
        jdbcTemplate.update("""
                UPDATE set_meal
                SET set_name = ?, meal_type = ?, content = ?, price = ?,
                    serving_time = ?, daily_limit = ?, allergen = ?, diet_tag = ?
                WHERE set_meal_id = ?
                """, s.setName(), s.mealType(), s.content(), s.price(),
                s.servingTime(), s.dailyLimit(), s.allergen(), s.dietTag(), id);
        return getOne(id);
    }

    // 4.1 套餐管理（四）：上架 / 下架
    @PatchMapping("/{id}/status")
    public SetMeal changeStatus(@PathVariable("id") String id, @RequestBody StatusRequest req) {
        String status = req.status() == null ? "" : req.status().trim();
        if (!STATUSES.contains(status)) throw bad("status 只能是 上架 或 下架");
        int n = jdbcTemplate.update(
                "UPDATE set_meal SET status = ? WHERE set_meal_id = ?", status, id);
        if (n == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "套餐不存在：" + id);
        return getOne(id);
    }

    // 按套餐编号查询一条，查不到抛 404
    private SetMeal getOne(String id) {
        List<SetMeal> rows = jdbcTemplate.query("""
                SELECT set_meal_id, set_name, meal_type, content, price,
                       serving_time, daily_limit, allergen, diet_tag, status
                FROM set_meal WHERE set_meal_id = ?
                """, ROW_MAPPER, id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "套餐不存在：" + id);
        }
        return rows.get(0);
    }

    // 校验并整理字段；只给“新建/修改”用，返回的 status 在新增时统一写“上架”
    private static SetMeal normalized(SetMealRequest req) {
        String name = req.setName() == null ? "" : req.setName().trim();
        if (name.isEmpty()) throw bad("setName 必填");
        if (name.length() > 20) throw bad("setName 不能超过 20 个字符");

        String mealType = req.mealType() == null ? "" : req.mealType().trim();
        if (!MEAL_TYPES.contains(mealType)) throw bad("mealType 只能是 早餐/午餐/晚餐");

        String content = req.content() == null ? "" : req.content().trim();
        if (content.isEmpty()) throw bad("content 必填");
        if (content.length() > 200) throw bad("content 不能超过 200 个字符");

        if (req.price() == null) throw bad("price 必填");
        if (req.price().compareTo(BigDecimal.ZERO) < 0) throw bad("price 不能为负数");
        if (req.price().compareTo(new BigDecimal("999999.99")) > 0) throw bad("price 超出范围");
        BigDecimal price = req.price().setScale(2, RoundingMode.HALF_UP);

        if (req.dailyLimit() != null && req.dailyLimit() < 0) throw bad("dailyLimit 不能为负数");

        String servingTime = trimToNull(req.servingTime());
        if (servingTime != null && servingTime.length() > 20) throw bad("servingTime 不能超过 20 个字符");

        String allergen = trimToNull(req.allergen());
        if (allergen != null && allergen.length() > 100) throw bad("allergen 不能超过 100 个字符");

        String dietTag = trimToNull(req.dietTag());
        if (dietTag != null && dietTag.length() > 50) throw bad("dietTag 不能超过 50 个字符");

        return new SetMeal(null, name, mealType, content, price,
                servingTime, req.dailyLimit(), allergen, dietTag, "上架");
    }

    // 生成形如 SET-L-014 的编号：早餐=B、午餐=L、晚餐=D，同一餐次流水号 +1
    private String nextId(String mealType) {
        String letter = switch (mealType) {
            case "早餐" -> "B";
            case "午餐" -> "L";
            default -> "D";
        };
        String prefix = "SET-" + letter + "-";
        Integer max = jdbcTemplate.queryForObject("""
                SELECT COALESCE(MAX(CAST(SUBSTRING(set_meal_id, 7) AS UNSIGNED)), 0)
                FROM set_meal WHERE set_meal_id LIKE ?
                """, Integer.class, prefix + "%");
        return String.format("%s%03d", prefix, (max == null ? 0 : max) + 1);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", ex.getStatusCode().value());
        body.put("message", ex.getReason());
        return ResponseEntity.status(ex.getStatusCode()).body(body);
    }
}