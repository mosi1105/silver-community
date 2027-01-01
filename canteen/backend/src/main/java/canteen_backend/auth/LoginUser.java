package canteen_backend.auth;

public record LoginUser(
        Long userId,
        String username,
        String realName,
        String phone,
        String role,
        String archiveId,
        String doctorId,
        String delivererId
) {
}
