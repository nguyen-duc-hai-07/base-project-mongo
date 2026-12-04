package org.oplearn.project.repository.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Đếm số lần nhập sai mật khẩu trong Redis:
 * <ul>
 *   <li>Lần sai đầu tiên: bắt đầu cửa sổ theo dõi {@code 15 phút}.</li>
 *   <li>Trong 15 phút nếu sai đủ {@code 5 lần}: chuyển TTL key sang {@code 5 phút} để khoá tạm.</li>
 *   <li>Nhập đúng hoặc hết TTL: key tự xoá / được xoá để reset về 0.</li>
 * </ul>
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class PasswordAttemptRedisRepository {
  public static final int MAX_FAILED_ATTEMPTS = 5;
  public static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(15);
  public static final Duration LOCK_DURATION = Duration.ofMinutes(5);

  private static final String LOGIN_FAIL_PREFIX = "auth:login_fail:";
  private static final String CHANGE_PWD_FAIL_PREFIX = "auth:pwd_change_fail:";

  private final StringRedisTemplate redisTemplate;

  public String loginKey(String username) {
    return buildKey(LOGIN_FAIL_PREFIX, username);
  }

  public String changePasswordKey(String userId) {
    return buildKey(CHANGE_PWD_FAIL_PREFIX, userId);
  }

  public boolean isLocked(String key) {
    if (!StringUtils.hasText(key)) {
      return false;
    }
    String value = redisTemplate.opsForValue().get(key);
    if (value == null) {
      return false;
    }
    try {
      return Long.parseLong(value) >= MAX_FAILED_ATTEMPTS;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  public long getRemainingLockSeconds(String key) {
    if (!StringUtils.hasText(key)) {
      return 0;
    }
    Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
    if (ttl == null || ttl <= 0) {
      return LOCK_DURATION.toSeconds();
    }
    return ttl;
  }

  public void recordFailure(String key) {
    if (!StringUtils.hasText(key)) {
      return;
    }
    Long count = redisTemplate.opsForValue().increment(key);
    if (count == null) {
      return;
    }
    if (count == 1L) {
      redisTemplate.expire(key, ATTEMPT_WINDOW);
    } else if (count == MAX_FAILED_ATTEMPTS) {
      redisTemplate.expire(key, LOCK_DURATION);
    }
    log.warn("(recordFailure) key={}, count={}/{}", key, count, MAX_FAILED_ATTEMPTS);
  }

  public void clearFailures(String key) {
    if (!StringUtils.hasText(key)) {
      return;
    }
    redisTemplate.delete(key);
  }

  private String buildKey(String prefix, String identifier) {
    if (!StringUtils.hasText(identifier)) {
      return null;
    }
    return prefix + identifier.trim().toLowerCase();
  }
}
