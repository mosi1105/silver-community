package canteen_backend.auth;

/**
 * 系统角色。role 字段以中文存入 sys_user.role，便于页面直接展示。
 */
public enum UserRole {
    RESIDENT("居民"),
    COMMUNITY_STAFF("社区工作人员"),
    COMMUNITY_ADMIN("社区管理员"),
    HEALTH_STATION("卫生服务站"),
    CANTEEN_STAFF("食堂运营人员"),
    DELIVERER("配送员");

    private final String label;

    UserRole(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static UserRole fromLabel(String label) {
        for (UserRole role : values()) {
            if (role.label.equals(label)) {
                return role;
            }
        }
        return null;
    }
}
