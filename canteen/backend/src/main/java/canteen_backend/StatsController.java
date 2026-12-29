package canteen_backend;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final JdbcTemplate jdbcTemplate;

    public StatsController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // 4.6 对账报表：按订餐日期区间汇总
    @GetMapping("/reconciliation")
    public Map<String, Object> reconciliation(
            @RequestParam(name = "from", required = false) String fromStr,
            @RequestParam(name = "to", required = false) String toStr) {

        LocalDate[] p = period(fromStr, toStr);
        LocalDate from = p[0], to = p[1];

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);

        // 订单总量、已履约金额、状态数量
        Map<String, Object> totals = jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS order_count,
                       COALESCE(SUM(order_amount), 0) AS order_amount_total,
                       COALESCE(SUM(CASE WHEN order_status IN ('已取餐','已完成')
                                         THEN order_amount ELSE 0 END), 0) AS settled_amount,
                       COALESCE(SUM(CASE WHEN order_status IN ('已取餐','已完成')
                                         THEN 1 ELSE 0 END), 0) AS completed_count,
                       COALESCE(SUM(CASE WHEN order_status IN ('待备餐','备餐中','配送中')
                                         THEN 1 ELSE 0 END), 0) AS pending_count,
                       COALESCE(SUM(CASE WHEN order_status = '已取消'
                                         THEN 1 ELSE 0 END), 0) AS cancelled_count
                FROM order_info
                WHERE meal_date BETWEEN ? AND ?
                """, Date.valueOf(from), Date.valueOf(to));
        result.putAll(totals);

        // 按餐次
        result.put("byMealType", jdbcTemplate.queryForList("""
                SELECT meal_type, COUNT(*) AS order_count,
                       COALESCE(SUM(order_amount), 0) AS amount
                FROM order_info
                WHERE meal_date BETWEEN ? AND ?
                GROUP BY meal_type
                ORDER BY FIELD(meal_type, '早餐', '午餐', '晚餐')
                """, Date.valueOf(from), Date.valueOf(to)));

        // 按就餐方式
        result.put("byDiningType", jdbcTemplate.queryForList("""
                SELECT dining_type, COUNT(*) AS order_count,
                       COALESCE(SUM(order_amount), 0) AS amount
                FROM order_info
                WHERE meal_date BETWEEN ? AND ?
                GROUP BY dining_type
                ORDER BY FIELD(dining_type, '堂食', '自取', '配送上门')
                """, Date.valueOf(from), Date.valueOf(to)));

        // 按套餐（销量）
        result.put("bySetMeal", jdbcTemplate.queryForList("""
                SELECT o.set_meal_id, COALESCE(s.set_name, '') AS set_name,
                       COUNT(*) AS order_count, COALESCE(SUM(o.order_amount), 0) AS amount
                FROM order_info o
                LEFT JOIN set_meal s ON s.set_meal_id = o.set_meal_id
                WHERE o.meal_date BETWEEN ? AND ?
                GROUP BY o.set_meal_id, s.set_name
                ORDER BY order_count DESC, o.set_meal_id
                """, Date.valueOf(from), Date.valueOf(to)));

        // 配送准时率：配送上门订单中，送达核销时间 <= 期望时间
        Map<String, Object> onTime = jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS delivered_count,
                       COALESCE(SUM(CASE WHEN p.node_time <= o.expect_time
                                         THEN 1 ELSE 0 END), 0) AS on_time_count
                FROM order_info o
                JOIN order_progress p ON p.order_id = o.order_id AND p.node = '送达核销'
                WHERE o.dining_type = '配送上门' AND o.meal_date BETWEEN ? AND ?
                """, Date.valueOf(from), Date.valueOf(to));
        long delivered = ((Number) onTime.get("delivered_count")).longValue();
        long onTimeCount = ((Number) onTime.get("on_time_count")).longValue();
        result.put("delivered_count", delivered);
        result.put("on_time_count", onTimeCount);
        result.put("on_time_rate", delivered == 0 ? null
                : BigDecimal.valueOf(onTimeCount)
                .divide(BigDecimal.valueOf(delivered), 4, RoundingMode.HALF_UP));

        // 已履约但还没评价的订单数
        Long unrated = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM order_info o
                WHERE o.meal_date BETWEEN ? AND ?
                  AND o.order_status IN ('已取餐','已完成')
                  AND NOT EXISTS (SELECT 1 FROM evaluation e WHERE e.order_id = o.order_id)
                """, Long.class, Date.valueOf(from), Date.valueOf(to));
        result.put("unrated_count", unrated);
        return result;
    }

    // 4.6 评价汇总：评分分布、平均分、回复情况 + 最近评价明细
    @GetMapping("/evaluations")
    public Map<String, Object> evaluations(
            @RequestParam(name = "from", required = false) String fromStr,
            @RequestParam(name = "to", required = false) String toStr) {

        LocalDate[] p = period(fromStr, toStr);
        LocalDate from = p[0], to = p[1];

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from);
        result.put("to", to);

        Map<String, Object> stats = jdbcTemplate.queryForMap("""
                SELECT COUNT(*) AS evaluation_count,
                       COALESCE(ROUND(AVG(e.score), 2), 0) AS avg_score,
                       COALESCE(SUM(CASE WHEN e.score = 1 THEN 1 ELSE 0 END), 0) AS score_1_count,
                       COALESCE(SUM(CASE WHEN e.score = 2 THEN 1 ELSE 0 END), 0) AS score_2_count,
                       COALESCE(SUM(CASE WHEN e.score = 3 THEN 1 ELSE 0 END), 0) AS score_3_count,
                       COALESCE(SUM(CASE WHEN e.score = 4 THEN 1 ELSE 0 END), 0) AS score_4_count,
                       COALESCE(SUM(CASE WHEN e.score = 5 THEN 1 ELSE 0 END), 0) AS score_5_count,
                       COALESCE(SUM(CASE WHEN e.reply IS NOT NULL AND TRIM(e.reply) <> ''
                                         THEN 1 ELSE 0 END), 0) AS replied_count
                FROM evaluation e
                JOIN order_info o ON o.order_id = e.order_id
                WHERE o.meal_date BETWEEN ? AND ?
                """, Date.valueOf(from), Date.valueOf(to));
        result.putAll(stats);

        Map<String, Object> distribution = new LinkedHashMap<>();
        for (int score = 1; score <= 5; score++) {
            distribution.put(String.valueOf(score), stats.get("score_" + score + "_count"));
        }
        result.put("scoreDistribution", distribution);

        long total = ((Number) stats.get("evaluation_count")).longValue();
        long replied = ((Number) stats.get("replied_count")).longValue();
        result.put("unreplied_count", total - replied);

        result.put("recentEvaluations", jdbcTemplate.queryForList("""
                SELECT e.eval_id, e.order_id, e.score, e.content, e.eval_time, e.reply
                FROM evaluation e
                JOIN order_info o ON o.order_id = e.order_id
                WHERE o.meal_date BETWEEN ? AND ?
                ORDER BY e.eval_time DESC, e.eval_id DESC
                LIMIT 20
                """, Date.valueOf(from), Date.valueOf(to)));
        return result;
    }

    // 统计条件：不传默认今天；只传 to 查当天；只传 from 查到今天
    private static LocalDate[] period(String fromStr, String toStr) {
        LocalDate today = LocalDate.now();
        LocalDate to = isBlank(toStr) ? today : parseDate(toStr);
        LocalDate from = isBlank(fromStr) ? to : parseDate(fromStr);
        if (from.isAfter(to)) throw bad("from 不能晚于 to");
        return new LocalDate[]{from, to};
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s.trim());
        } catch (DateTimeParseException ex) {
            throw bad("日期格式必须是 YYYY-MM-DD");
        }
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