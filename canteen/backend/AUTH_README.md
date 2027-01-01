# 用户登录基础服务（canteen/backend）

公共登录服务，供 5 个子系统共用；账号表 `sys_user`、令牌表 `sys_user_token`。

## 1. 初始化数据库

执行建表和测试账号脚本：

```sql
SOURCE C:/Users/29587/Documents/silver-community/canteen/sql/00_auth_user.sql;
```

也可以用 MySQL 客户端打开 `canteen/sql/00_auth_user.sql` 后执行。

## 2. 启动后端

```powershell
cd C:\Users\29587\Documents\silver-community\canteen\backend
.\mvnw.cmd spring-boot:run
```

默认地址：`http://localhost:8080`

## 3. 接口

### 3.1 登录

`POST /api/auth/login`

请求体：

```json
{
  "username": "resident01",
  "password": "123456"
}
```

成功返回：

```json
{
  "token": "32位token",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "expireTime": "2027-01-03T10:00:00",
  "user": {
    "userId": 1,
    "username": "resident01",
    "realName": "张大爷",
    "phone": "13800000001",
    "role": "居民",
    "roleCode": "RESIDENT",
    "archiveId": "ELD-2026-00128",
    "doctorId": null,
    "delivererId": null
  }
}
```

### 3.2 当前登录用户

`GET /api/auth/me`

请求头：

```
Authorization: Bearer <token>
```

### 3.3 退出登录

`POST /api/auth/logout`

请求头：

```
Authorization: Bearer <token>
```

## 4. 测试账号（密码均为 `123456`）

| 用户名 | 角色 | 关联业务编号 |
|---|---|---|
| `resident01` | 居民 | `archiveId = ELD-2026-00128` |
| `staff01` | 社区工作人员 | — |
| `admin01` | 社区管理员 | — |
| `doctor01` | 卫生服务站 | `doctorId = 010001` |
| `canteen01` | 食堂运营人员 | — |
| `deliverer01` | 配送员 | `delivererId = D001` |

## 5. 在其他接口中校验登录

在其他 Controller 中注入 `AuthService`，调用：

```java
LoginUser user = authService.requireUser(request);
```

即可获取当前登录用户；未登录或 token 失效会返回 401。

需要按角色控制时：

```java
LoginUser user = authService.requireRole(request, UserRole.CANTEEN_STAFF, UserRole.COMMUNITY_ADMIN);
```

角色不匹配会返回 403。

> 说明：目前没有强制拦截已有的社区食堂业务接口，避免影响你原来的 Apifox 接口测试；等前端联调或需要权限控制时，再在业务接口里统一加 `requireUser(request)` 或 `requireRole(request, ...)`。

## 6. 实现说明

- 密码使用 JDK 自带 `PBKDF2WithHmacSHA256` 哈希保存，不存明文。
- token 为 32 位 UUID，存数据库，过期时间 24 小时；退出登录会删除 token。
- 角色定义在 `UserRole`：居民、社区工作人员、社区管理员、卫生服务站、食堂运营人员、配送员。
- 测试账号的 `archive_id`、`doctor_id`、`deliverer_id` 与基础数据维护/社区食堂编号口径对齐。
