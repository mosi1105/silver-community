package canteen_backend.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 登录：请求体 {"username":"resident01","password":"123456"}
     * 返回 token、过期时间和用户信息。
     */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest req) {
        return authService.login(req);
    }

    /**
     * 当前登录用户：请求头 Authorization: Bearer <token>
     */
    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        LoginUser user = authService.requireUser(request);
        return authService.userView(user);
    }

    /**
     * 退出登录：删除当前 token。
     */
    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        authService.logout(request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "已退出登录");
        return result;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", ex.getStatusCode().value());
        body.put("message", ex.getReason());
        return ResponseEntity.status(ex.getStatusCode()).body(body);
    }
}
