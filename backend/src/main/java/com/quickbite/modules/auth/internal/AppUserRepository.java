package com.quickbite.modules.auth.internal;

import com.quickbite.platform.session.SessionRole;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 用户账户与商家门店授权关系 {@code app_user}、{@code merchant_store} 的只读查询与用户写入映射。
 */
@Repository
public class AppUserRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public AppUserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 按唯一登录手机号查询用户及其密码哈希。
     *
     * @param phone 规范化后的登录手机号
     * @return 用户认证记录；手机号不存在时为空
     */
    public Optional<StoredUser> findByPhone(String phone) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, email, password_hash, full_name, phone, role
                          FROM app_user
                         WHERE phone = :phone
                        """)
                .param("phone", phone)
                .query((resultSet, rowNumber) -> mapStoredUser(resultSet))
                .optional();
    }

    /**
     * 按用户 ID 查询用户资料与密码哈希。
     *
     * @param userId 用户 ID
     * @return 用户认证记录；用户不存在时为空
     */
    public Optional<StoredUser> findById(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, email, password_hash, full_name, phone, role
                          FROM app_user
                         WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> mapStoredUser(resultSet))
                .optional();
    }

    /**
     * 判断手机号是否已被注册。
     *
     * @param phone 规范化后的登录手机号
     * @return 已存在返回 {@code true}
     */
    public boolean existsByPhone(String phone) {
        Integer count = jdbcClient
                .sql("SELECT COUNT(*) FROM app_user WHERE phone = :phone")
                .param("phone", phone)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    /**
     * 写入新用户并返回数据库生成的主键。
     *
     * @param email 可选联系邮箱；未填写时为 {@code null}
     * @param passwordHash BCrypt 密码哈希
     * @param fullName 用户姓名
     * @param phone 联系电话；未填写时为 {@code null}
     * @param role 用户角色
     * @return 新生成的 {@code app_user.user_id}
     */
    public long insert(String email, String passwordHash, String fullName, String phone, SessionRole role) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO app_user (
                            email, password_hash, full_name, phone, role, created_at, updated_at
                        )
                        VALUES (:email, :passwordHash, :fullName, :phone, :role, NOW(), NOW())
                        """)
                .param("email", email)
                .param("passwordHash", passwordHash)
                .param("fullName", fullName)
                .param("phone", phone)
                .param("role", role.name())
                .update(keyHolder, "user_id");
        if (inserted != 1) {
            throw new IllegalStateException("App user row was not inserted.");
        }
        Number generatedId = Objects.requireNonNull(keyHolder.getKey(), "app_user user_id was not generated.");
        return generatedId.longValue();
    }

    /**
     * 更新用户姓名与联系电话并刷新 {@code updated_at}。
     *
     * @param userId 用户 ID
     * @param fullName 新姓名
     * @param phone 新联系电话；可为 {@code null}
     * @return 更新后的用户认证记录；用户不存在时为空
     */
    public Optional<StoredUser> updateProfile(long userId, String fullName, String phone) {
        int updated = jdbcClient
                .sql(
                        """
                        UPDATE app_user
                           SET full_name = :fullName,
                               phone = :phone,
                               updated_at = NOW()
                         WHERE user_id = :userId
                        """)
                .param("userId", userId)
                .param("fullName", fullName)
                .param("phone", phone)
                .update();
        if (updated != 1) {
            return Optional.empty();
        }
        return findById(userId);
    }

    /**
     * 判断用户是否拥有指定门店的管理授权。
     *
     * @param userId 用户 ID
     * @param storeId 门店 ID
     * @return {@code merchant_store} 中存在授权关系时返回 {@code true}
     */
    public boolean hasMerchantStore(long userId, long storeId) {
        Integer count = jdbcClient
                .sql(
                        """
                        SELECT COUNT(*)
                          FROM merchant_store
                         WHERE user_id = :userId
                           AND store_id = :storeId
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    private static StoredUser mapStoredUser(ResultSet resultSet) throws SQLException {
        return new StoredUser(
                resultSet.getLong("user_id"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                resultSet.getString("full_name"),
                resultSet.getString("phone"),
                SessionRole.valueOf(resultSet.getString("role")));
    }
}
