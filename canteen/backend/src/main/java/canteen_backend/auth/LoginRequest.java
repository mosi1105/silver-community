package canteen_backend.auth;

public record LoginRequest(
        String username,
        String password
) {
}
