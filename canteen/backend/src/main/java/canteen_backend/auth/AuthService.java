package canteen_backend.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 基础登录服务：登录、token 校验、当前用户、退出登录。
 * token 存数据库表 sys_user_token，服务重启后仍然有效。
 */
@Service
public class AuthService {

    private static final long TOKEN_EXPIRE_HOURS = 24L;

    private final JdbcTemplate jdbcTemplate;

    public AuthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Object> login(LoginRequest req) {
        String username = req == null || req.username() == null ? "" : req.username().trim();
        String password = req == null || req.password() == null ? "" : req.password();
        if (username.isEmpty() || password.isEmpty()) {
            throw bad("用户名和密码必填");
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT user_id, username, password_hash, real_name, phone, role,
                       archive_id, doctor_id, deliverer_id, status
                FROM sys_user
                WHERE username = ?
                """, username);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        Map<String, Object> row = rows.get(0);
        if (!"启用".equals(row.get("status"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "账号已被禁用");
        }

        String storedHash = String.valueOf(row.get("password_hash"));
        if (!PasswordHasher.matches(password, storedHash)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }

        long userId = ((Number) row.get("user_id")).longValue();
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LocalDateTime expireTime = now.plusHours(TOKEN_EXPIRE_HOURS);

        // 清理过期 token，再生成新 token
        jdbcTemplate.update("DELETE FROM sys_user_token WHERE expire_time <= ?", now);
        String token = UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.update("""
                INSERT INTO sys_user_token (token, user_id, expire_time, create_time)
                VALUES (?, ?, ?, ?)
                """, token, userId, expireTime, now);
        jdbcTemplate.update("UPDATE sys_user SET last_login_time = ? WHERE user_id = ?", now, userId);

        LoginUser user = toLoginUser(row);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", token);
        result.put("tokenType", "Bearer");
        result.put("expiresIn", TOKEN_EXPIRE_HOURS * 3600L);
        result.put("expireTime", expireTime);
        result.put("user", userView(user));
        return result;
    }

    public LoginUser requireUser(HttpServletRequest request) {
        String token = extractToken(request);
        if (token == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录：请求头缺少 Authorization: Bearer <token>");
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT u.user_id, u.username, u.real_name, u.phone, u.role,
                       u.archive_id, u.doctor_id, u.deliverer_id
                FROM sys_user_token t
                JOIN sys_user u ON u.user_id = t.user_id
                WHERE t.token = ?
                  AND t.expire_time > NOW()
                  AND u.status = '启用'
                """, token);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "登录已失效，请重新登录");
        }
        return toLoginUser(rows.get(0));
    }

    public LoginUser requireRole(HttpServletRequest request, UserRole... roles) {
        LoginUser user = requireUser(request);
        UserRole current = UserRole.fromLabel(user.role());
        for (UserRole role : roles) {
            if (role == current) {
                return user;
            }
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前角色无权访问该接口");
    }

    public void logout(HttpServletRequest request) {
        String token = extractToken(request);
        if (token == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        jdbcTemplate.update("DELETE FROM sys_user_token WHERE token = ?", token);
    }

    public Map<String, Object> userView(LoginUser user) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("userId", user.userId());
        view.put("username", user.username());
        view.put("realName", user.realName());
        view.put("phone", user.phone());
        view.put("role", user.role());
        UserRole role = UserRole.fromLabel(user.role());
        view.put("roleCode", role == null ? null : role.name());
        view.put("archiveId", user.archiveId());
        view.put("doctorId", user.doctorId());
        view.put("delivererId", user.delivererId());
        return view;
    }

    private static LoginUser toLoginUser(Map<String, Object> row) {
        return new LoginUser(
                ((Number) row.get("user_id")).longValue(),
                string(row.get("username")),
                string(row.get("real_name")),
                string(row.get("phone")),
                string(row.get("role")),
                string(row.get("archive_id")),
                string(row.get("doctor_id")),
                string(row.get("deliverer_id"))
        );
    }

    private static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || header.isBlank()) {
            return null;
        }
        String value = header.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            value = value.substring(7).trim();
        }
        return value.isEmpty() ? null : value;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
