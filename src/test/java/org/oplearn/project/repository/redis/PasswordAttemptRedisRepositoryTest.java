package org.oplearn.project.repository.redis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordAttemptRedisRepositoryTest {

  @Mock
  private StringRedisTemplate redisTemplate;
  @Mock
  private ValueOperations<String, String> valueOperations;

  private PasswordAttemptRedisRepository repository;

  @BeforeEach
  void setUp() {
    repository = new PasswordAttemptRedisRepository(redisTemplate);
  }

  @Test
  void recordFailure_firstFailureSets15MinuteWindow() {
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.increment("auth:login_fail:alice")).thenReturn(1L);

    repository.recordFailure("auth:login_fail:alice");

    verify(redisTemplate).expire("auth:login_fail:alice", Duration.ofMinutes(15));
  }

  @Test
  void recordFailure_intermediateFailureDoesNotResetTtl() {
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.increment("auth:login_fail:alice")).thenReturn(3L);

    repository.recordFailure("auth:login_fail:alice");

    verify(redisTemplate, never()).expire(eq("auth:login_fail:alice"), any(Duration.class));
  }

  @Test
  void recordFailure_fifthFailureSets5MinuteLock() {
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.increment("auth:login_fail:alice")).thenReturn(5L);

    repository.recordFailure("auth:login_fail:alice");

    verify(redisTemplate).expire("auth:login_fail:alice", Duration.ofMinutes(5));
  }

  @Test
  void isLocked_returnsTrueAtThresholdAndReadsRemainingSeconds() {
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.get("auth:login_fail:alice")).thenReturn("5");
    when(redisTemplate.getExpire("auth:login_fail:alice", TimeUnit.SECONDS)).thenReturn(240L);

    assertTrue(repository.isLocked("auth:login_fail:alice"));
    assertEquals(240L, repository.getRemainingLockSeconds("auth:login_fail:alice"));
  }

  @Test
  void isLocked_returnsFalseBelowThreshold() {
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.get("auth:login_fail:alice")).thenReturn("4");

    assertFalse(repository.isLocked("auth:login_fail:alice"));
  }

  @Test
  void clearFailures_deletesKey() {
    repository.clearFailures("auth:login_fail:alice");

    verify(redisTemplate).delete("auth:login_fail:alice");
  }
}
