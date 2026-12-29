package canteen_backend;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final Set<String> MEAL_TYPES = Set.of("早餐", "午餐", "晚餐");
    private static final Set<String> DINING_TYPES = Set.of("堂食", "自取", "配送上门");
    private static final Set<String> DIET_REQS = Set.of("常规", "低盐", "低糖", "软食", "流食");

    private final JdbcTemplate jdbcTemplate;

    public OrderController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestBody OrderCreateRequest req) {
        // 1. 必填项校验
        if (req.archiveId() == null || req.archiveId().isBlank()
                || req.mealDate() == null || req.mealType() == null
                || req.setMealId() == null || req.setMealId().isBlank()
                || req.diningType() == null) {
            throw bad("archiveId、mealDate、mealType、setMealId、diningType 必填");
        }
        if (!MEAL_TYPES.contains(req.mealType())) throw bad("mealType 只能是 早餐/午餐/晚餐");
        if (!DINING_TYPES.contains(req.diningType())) throw bad("diningType 只能是 堂食/自取/配送上门");

        String dietReq = (req.dietReq() == null || req.dietReq().isBlank()) ? "常规" : req.dietReq();
        if (!DIET_REQS.contains(dietReq)) throw bad("dietReq 取值不合法");

        boolean delivery = "配送上门".equals(req.diningType());
        if (delivery && (req.addressId() == null || req.addressId().isBlank()
                || req.expectTime() == null)) {
            throw bad("配送上门必须填 addressId 和 expectTime");
        }

        // 2. 查套餐（价格、餐次、状态以数据库为准）
        List<Map<String, Object>> meals = jdbcTemplate.queryForList(
                "SELECT meal_type, price, status, allergen, diet_tag FROM set_meal WHERE set_meal_id = ?",
                req.setMealId());
        if (meals.isEmpty()) throw bad("套餐不存在：" + req.setMealId());
        Map<String, Object> meal = meals.get(0);
        if (!"上架".equals(meal.get("status"))) throw bad("套餐已下架");
        if (!req.mealType().equals(meal.get("meal_type"))) throw bad("该套餐不适用于这个餐次");
        BigDecimal amount = (BigDecimal) meal.get("price");

        // 3. 膳食禁忌校验（4.2.2）
        List<Map<String, Object>> healths = jdbcTemplate.queryForList(
                "SELECT allergic_history, chronic_tags FROM health_mock WHERE archive_id = ?",
                req.archiveId());
        if (healths.isEmpty()) throw bad("未找到该居民的健康档案：" + req.archiveId());
        Map<String, Object> health = healths.get(0);

        List<String> conflicts = new ArrayList<>();
        for (String allergy : splitTags(health.get("allergic_history"))) {
            for (String allergen : splitTags(meal.get("allergen"))) {
                if (allergy.contains(allergen) || allergen.contains(allergy)) {
                    conflicts.add("过敏原冲突：套餐含 " + allergen + "，健康档案过敏史含 " + allergy);
                }
            }
        }

        String chronic = health.get("chronic_tags") == null ? "" : health.get("chronic_tags").toString();
        String dietTag = meal.get("diet_tag") == null ? "" : meal.get("diet_tag").toString();
        if (chronic.contains("高血压") && !dietTag.contains("低盐")) {
            conflicts.add("慢病冲突：高血压居民应选含“低盐”标签的套餐，该套餐膳食标签为“"
                    + (dietTag.isBlank() ? "无" : dietTag) + "”");
        }
        if (chronic.contains("糖尿病") && !dietTag.contains("低糖")) {
            conflicts.add("慢病冲突：糖尿病居民应选含“低糖”标签的套餐，该套餐膳食标签为“"
                    + (dietTag.isBlank() ? "无" : dietTag) + "”");
        }

        if (!conflicts.isEmpty() && !Boolean.TRUE.equals(req.confirmConflict())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    String.join("；", conflicts) + "。如仍要下单，请在请求 JSON 里加 confirmConflict=true 后再提交");
        }

        // 3. 支付校验（4.2.3，内置模拟支付）
        if (!Boolean.TRUE.equals(req.payConfirmed())) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "尚未完成支付：请把请求 JSON 中的 payConfirmed 设为 true 后再提交（4.2.3 支付）");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "支付失败：订单金额不合法");
        }
        String payResult = "支付成功";
        BigDecimal paidAmount = amount;

        // 3. 生成订单号、取餐码、时间
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE); // yyyyMMdd
        String prefix = "MEAL-" + day + "-";
        Long used = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_info WHERE order_id LIKE ?",
                Long.class, prefix + "%");
        String orderId = prefix + String.format("%04d", used + 1);

        String pickupCode = delivery ? null
                : UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        LocalDateTime now = LocalDateTime.now().withNano(0);

        // 4. 写订单（order_status 不写 → 用数据库默认值 待备餐）
        jdbcTemplate.update("""
                INSERT INTO order_info
                    (order_id, archive_id, meal_date, meal_type, set_meal_id, dining_type,
                     diet_req, address_id, expect_time, pickup_code, order_amount, order_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                orderId, req.archiveId(), req.mealDate(), req.mealType(), req.setMealId(),
                req.diningType(), dietReq, req.addressId(), req.expectTime(),
                pickupCode, amount, now);

        // 5. 写第一条进度：下单
        jdbcTemplate.update("""
                INSERT INTO order_progress (order_id, node, node_time, operator)
                VALUES (?, '下单', ?, '居民')
                """, orderId, now);

        // 6. 返回结果
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("orderStatus", "待备餐");
        result.put("orderAmount", amount);
        result.put("payResult", payResult);
        result.put("paidAmount", paidAmount);
        result.put("pickupCode", pickupCode);
        result.put("orderTime", now);
        return result;
    }

    // 4.3 备餐派送（一）：食堂查询待备餐订单
    @GetMapping("/pending")
    public List<Map<String, Object>> listPending() {
        return jdbcTemplate.queryForList("""
                SELECT order_id, archive_id, meal_type, set_meal_id, dining_type,
                       diet_req, expect_time, order_amount, order_time
                FROM order_info
                WHERE order_status = '待备餐'
                ORDER BY order_time
                """);
    }

    // 4.3 备餐派送（二）：食堂接单，待备餐 -> 备餐中，并记一条“备餐”进度
    @PostMapping("/{orderId}/prepare")
    @Transactional
    public Map<String, Object> prepare(@PathVariable("orderId") String orderId) {
        int n = jdbcTemplate.update(
                "UPDATE order_info SET order_status = '备餐中' WHERE order_id = ? AND order_status = '待备餐'",
                orderId);
        if (n == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "只有待备餐的订单才能开始备餐");
        }
        LocalDateTime now = LocalDateTime.now().withNano(0);
        jdbcTemplate.update("""
                INSERT INTO order_progress (order_id, node, node_time, operator)
                VALUES (?, '备餐', ?, '食堂')
                """, orderId, now);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("orderStatus", "备餐中");
        result.put("node", "备餐");
        result.put("nodeTime", now);
        return result;
    }

    // 4.3 备餐派送（三）：装盒
    @PostMapping("/{orderId}/pack")
    @Transactional
    public Map<String, Object> pack(@PathVariable("orderId") String orderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_status FROM order_info WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在：" + orderId);
        }
        String status = String.valueOf(rows.get(0).get("order_status"));
        Long packed = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_progress WHERE order_id = ? AND node = '装盒'",
                Long.class, orderId);
        if (!"备餐中".equals(status) || packed > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    packed > 0 ? "该订单已经装盒" : "只有备餐中的订单才能装盒");
        }

        LocalDateTime now = LocalDateTime.now().withNano(0);
        jdbcTemplate.update("""
                INSERT INTO order_progress (order_id, node, node_time, operator)
                VALUES (?, '装盒', ?, '食堂')
                """, orderId, now);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("orderStatus", "备餐中");
        result.put("node", "装盒");
        result.put("nodeTime", now);
        return result;
    }
    // 4.3 备餐派送（四）：装盒后派单，备餐中 -> 配送中
    @PostMapping("/{orderId}/dispatch")
    @Transactional
    public Map<String, Object> dispatch(@PathVariable("orderId") String orderId,
                                        @RequestBody DispatchRequest req) {
        String delivererId = req.delivererId() == null ? "" : req.delivererId().trim();
        if (delivererId.isEmpty()) throw bad("delivererId 必填");
        if (delivererId.length() > 8) throw bad("delivererId 不能超过 8 个字符");

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_status, dining_type FROM order_info WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在：" + orderId);
        }
        String status = String.valueOf(rows.get(0).get("order_status"));
        String diningType = String.valueOf(rows.get(0).get("dining_type"));
        if (!"配送上门".equals(diningType)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "只有配送上门的订单才能派单");
        }
        if (!"备餐中".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "只有备餐中的订单才能派单");
        }

        Long packed = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_progress WHERE order_id = ? AND node = '装盒'",
                Long.class, orderId);
        if (packed == null || packed == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先完成装盒再派单");
        }

        int n = jdbcTemplate.update(
                "UPDATE order_info SET order_status = '配送中', deliverer_id = ? WHERE order_id = ? AND order_status = '备餐中'",
                delivererId, orderId);
        if (n == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "订单状态已经变化，请刷新重试");
        }

        LocalDateTime now = LocalDateTime.now().withNano(0);
        jdbcTemplate.update("""
            INSERT INTO order_progress (order_id, node, node_time, deliverer_id, operator)
            VALUES (?, '配送中', ?, ?, '食堂')
            """, orderId, now, delivererId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("orderStatus", "配送中");
        result.put("delivererId", delivererId);
        result.put("node", "配送中");
        result.put("nodeTime", now);
        return result;
    }

    // 4.4 核销签收：堂食/自取凭取餐码，配送上门凭送达照片
    @PostMapping("/{orderId}/receive")
    @Transactional
    public Map<String, Object> receive(@PathVariable("orderId") String orderId,
                                       @RequestBody ReceiveRequest req) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT order_status, dining_type, pickup_code, deliverer_id FROM order_info WHERE order_id = ?",
                orderId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在：" + orderId);
        }
        Map<String, Object> row = rows.get(0);
        String status = String.valueOf(row.get("order_status"));
        String diningType = String.valueOf(row.get("dining_type"));
        boolean delivery = "配送上门".equals(diningType);

        if (delivery) {
            if (!"配送中".equals(status)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "只有配送中的订单才能签收");
            }
        } else {
            if (!"备餐中".equals(status)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "只有备餐中的订单才能核销取餐");
            }
        }

        Long packed = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_progress WHERE order_id = ? AND node = '装盒'",
                Long.class, orderId);
        if (packed == null || packed == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先完成装盒再核销签收");
        }

        if (delivery) {
            if (req.checkPhoto() == null || req.checkPhoto().isBlank()) {
                throw bad("配送签收必须填写 checkPhoto（送达照片路径或编号）");
            }
            if (req.checkPhoto().length() > 200) {
                throw bad("checkPhoto 不能超过 200 个字符");
            }
        } else {
            String dbCode = row.get("pickup_code") == null ? "" : String.valueOf(row.get("pickup_code"));
            if (req.pickupCode() == null || !dbCode.equalsIgnoreCase(req.pickupCode().trim())) {
                throw bad("取餐码不正确");
            }
        }

        String newStatus = delivery ? "已完成" : "已取餐";
        String photo = delivery ? req.checkPhoto().trim() : "—";
        LocalDateTime now = LocalDateTime.now().withNano(0);

        int n = jdbcTemplate.update("""
            UPDATE order_info SET order_status = ?, check_time = ?, check_photo = ?
            WHERE order_id = ? AND order_status = ?
            """, newStatus, now, photo, orderId, status);
        if (n == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "订单状态已经变化，请刷新重试");
        }

        Object deliverer = row.get("deliverer_id");
        String operator = delivery ? String.valueOf(deliverer) : "居民";
        jdbcTemplate.update("""
            INSERT INTO order_progress (order_id, node, node_time, deliverer_id, operator)
            VALUES (?, '送达核销', ?, ?, ?)
            """, orderId, now, deliverer, operator);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("orderId", orderId);
        result.put("orderStatus", newStatus);
        result.put("checkTime", now);
        result.put("checkPhoto", photo);
        result.put("node", "送达核销");
        result.put("nodeTime", now);
        return result;
    }

    // 4.5 评价管理（一）：居民评价，已取餐/已完成可评，一单一评
    @PostMapping("/{orderId}/evaluation")
    @Transactional
    public Map<String, Object> evaluate(@PathVariable("orderId") String orderId,
                                        @RequestBody EvaluationRequest req) {
        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "SELECT order_status FROM order_info WHERE order_id = ?", orderId);
        if (orders.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "订单不存在：" + orderId);
        }
        String status = String.valueOf(orders.get(0).get("order_status"));
        if (!Set.of("已取餐", "已完成").contains(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "只有已取餐或已完成的订单才能评价");
        }
        if (req.score() == null) throw bad("score 必填");
        if (req.score() < 1 || req.score() > 5) throw bad("score 必须是 1~5 的整数");

        String content = req.content() == null ? null : req.content().trim();
        if (content != null && content.length() > 200) throw bad("content 不能超过 200 个字符");

        Long cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation WHERE order_id = ?", Long.class, orderId);
        if (cnt != null && cnt > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该订单已经评价过（一单一评）");
        }

        LocalDateTime now = LocalDateTime.now().withNano(0);
        jdbcTemplate.update("""
            INSERT INTO evaluation (order_id, score, content, eval_time)
            VALUES (?, ?, ?, ?)
            """, orderId, req.score(), content, now);
        return evaluationResult(orderId);
    }

    // 4.5 评价管理（二）：运营方回复评价（可选）
    @PostMapping("/{orderId}/evaluation/reply")
    public Map<String, Object> replyEvaluation(@PathVariable("orderId") String orderId,
                                               @RequestBody EvaluationReplyRequest req) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT eval_id FROM evaluation WHERE order_id = ?", orderId);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该订单还没有评价：" + orderId);
        }
        String reply = req.reply() == null ? "" : req.reply().trim();
        if (reply.isEmpty()) throw bad("reply 必填");
        if (reply.length() > 200) throw bad("reply 不能超过 200 个字符");
        jdbcTemplate.update("UPDATE evaluation SET reply = ? WHERE order_id = ?", reply, orderId);
        return evaluationResult(orderId);
    }

    // 4.5 评价管理（三）：查询某个订单的评价
    @GetMapping("/{orderId}/evaluation")
    public Map<String, Object> getEvaluation(@PathVariable("orderId") String orderId) {
        Long cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation WHERE order_id = ?", Long.class, orderId);
        if (cnt == null || cnt == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "该订单还没有评价：" + orderId);
        }
        return evaluationResult(orderId);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
    private static List<String> splitTags(Object value) {
        if (value == null) return List.of();
        List<String> tags = new ArrayList<>();
        for (String part : value.toString().split("[、,，]")) {
            if (!part.isBlank()) tags.add(part.trim());
        }
        return tags;
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", ex.getStatusCode().value());
        body.put("message", ex.getReason());
        return ResponseEntity.status(ex.getStatusCode()).body(body);
    }
    private Map<String, Object> evaluationResult(String orderId) {
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT eval_id, order_id, score, content, eval_time, reply FROM evaluation WHERE order_id = ?",
                orderId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("evalId", row.get("eval_id"));
        result.put("orderId", row.get("order_id"));
        result.put("score", row.get("score"));
        result.put("content", row.get("content"));
        result.put("evalTime", row.get("eval_time"));
        result.put("reply", row.get("reply"));
        return result;
    }
}
