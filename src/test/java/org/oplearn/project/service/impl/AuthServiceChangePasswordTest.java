package org.oplearn.project.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.oplearn.project.dto.request.ChangePasswordRequest;
import org.oplearn.project.dto.request.LoginRequest;
import org.oplearn.project.entity.User;
import org.oplearn.project.enums.UserRole;
import org.oplearn.project.enums.UserStatus;
import org.oplearn.project.exception.IncorrectOldPasswordException;
import org.oplearn.project.exception.InvalidCredentialException;
import org.oplearn.project.exception.PasswordNotSetException;
import org.oplearn.project.exception.SameAsOldPasswordException;
import org.oplearn.project.exception.base.BaseException;
import org.oplearn.project.repository.UserRepository;
import org.oplearn.project.repository.redis.OtpRedisRepository;
import org.oplearn.project.repository.redis.PasswordAttemptRedisRepository;
import org.oplearn.project.repository.redis.TokenRedisRepository;
import org.oplearn.project.security.jwt.JwtTokenProvider;
import org.oplearn.project.service.EmailService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceChangePasswordTest {

  @Mock
  private UserRepository userRepository;
  @Mock
  private TokenRedisRepository tokenRedisRepository;
  @Mock
  private OtpRedisRepository otpRedisRepository;
  @Mock
  private PasswordAttemptRedisRepository passwordAttemptRedisRepository;
  @Mock
  private EmailService emailService;
  @Mock
  private JwtTokenProvider jwtTokenProvider;
  @Mock
  private ApplicationEventPublisher eventPublisher;

  private PasswordEncoder passwordEncoder;
  private AuthServiceImpl authService;

  @BeforeEach
  void setUp() {
    passwordEncoder = new BCryptPasswordEncoder();
    authService = new AuthServiceImpl(
        userRepository,
        tokenRedisRepository,
        otpRedisRepository,
        passwordAttemptRedisRepository,
        emailService,
        jwtTokenProvider,
        passwordEncoder,
        eventPublisher
    );
    lenient().when(passwordAttemptRedisRepository.loginKey("alice")).thenReturn("auth:login_fail:alice");
    lenient().when(passwordAttemptRedisRepository.changePasswordKey("u1")).thenReturn("auth:pwd_change_fail:u1");
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("alice", null, List.of())
    );
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void changePassword_succeedsWhenOldPasswordMatchesAndNewDiffers() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(passwordEncoder.encode("OldPass123!"))
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));

    authService.changePassword(new ChangePasswordRequest("OldPass123!", "NewPass456!"));

    assertTrue(passwordEncoder.matches("NewPass456!", user.getPassword()));
    verify(passwordAttemptRedisRepository).clearFailures("auth:pwd_change_fail:u1");
    verify(userRepository).save(user);
  }

  @Test
  void changePassword_recordsFailureOnWrongOldPassword() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(passwordEncoder.encode("OldPass123!"))
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));

    IncorrectOldPasswordException ex = assertThrows(
        IncorrectOldPasswordException.class,
        () -> authService.changePassword(new ChangePasswordRequest("WrongPass!", "NewPass456!"))
    );

    assertEquals("org.oplearn.project.exception.IncorrectOldPasswordException", ex.getCode());
    verify(passwordAttemptRedisRepository).recordFailure("auth:pwd_change_fail:u1");
    verify(userRepository, never()).save(user);
  }

  @Test
  void changePassword_blocksWhenLocked() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(passwordEncoder.encode("OldPass123!"))
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));
    when(passwordAttemptRedisRepository.isLocked("auth:pwd_change_fail:u1")).thenReturn(true);
    when(passwordAttemptRedisRepository.getRemainingLockSeconds("auth:pwd_change_fail:u1")).thenReturn(180L);

    BaseException ex = assertThrows(
        BaseException.class,
        () -> authService.changePassword(new ChangePasswordRequest("OldPass123!", "NewPass456!"))
    );

    assertEquals(429, ex.getStatus());
    assertEquals("180", ex.getParams().get("seconds"));
    verify(passwordAttemptRedisRepository, never()).recordFailure(any());
    verify(userRepository, never()).save(user);
  }

  @Test
  void changePassword_rejectsSameAsOldPassword() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(passwordEncoder.encode("OldPass123!"))
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));

    SameAsOldPasswordException ex = assertThrows(
        SameAsOldPasswordException.class,
        () -> authService.changePassword(new ChangePasswordRequest("OldPass123!", "OldPass123!"))
    );

    assertEquals("org.oplearn.project.exception.SameAsOldPasswordException", ex.getCode());
    verify(passwordAttemptRedisRepository).clearFailures("auth:pwd_change_fail:u1");
    verify(userRepository, never()).save(user);
  }

  @Test
  void changePassword_rejectsAccountWithoutLocalPassword() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(null)
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));

    PasswordNotSetException ex = assertThrows(
        PasswordNotSetException.class,
        () -> authService.changePassword(new ChangePasswordRequest("OldPass123!", "NewPass456!"))
    );

    assertEquals("org.oplearn.project.exception.PasswordNotSetException", ex.getCode());
    verify(userRepository, never()).save(user);
  }

  @Test
  void login_blocksImmediatelyWhenLocked() {
    when(passwordAttemptRedisRepository.isLocked("auth:login_fail:alice")).thenReturn(true);
    when(passwordAttemptRedisRepository.getRemainingLockSeconds("auth:login_fail:alice")).thenReturn(295L);

    BaseException ex = assertThrows(
        BaseException.class,
        () -> authService.login(new LoginRequest("alice", "WrongPass!"))
    );

    assertEquals(429, ex.getStatus());
    assertEquals("295", ex.getParams().get("seconds"));
    verify(userRepository, never()).findByUsernameAndIsDeletedFalse(any());
    verify(passwordAttemptRedisRepository, never()).recordFailure(any());
  }

  @Test
  void login_recordsFailureOnWrongPassword() {
    User user = User.builder()
        .id("u1")
        .username("alice")
        .password(passwordEncoder.encode("Secret123!"))
        .role(UserRole.USER)
        .status(UserStatus.ACTIVE)
        .build();
    when(userRepository.findByUsernameAndIsDeletedFalse("alice")).thenReturn(Optional.of(user));

    assertThrows(
        InvalidCredentialException.class,
        () -> authService.login(new LoginRequest("alice", "WrongPass!"))
    );

    verify(passwordAttemptRedisRepository).recordFailure("auth:login_fail:alice");
    verify(passwordAttemptRedisRepository, never()).clearFailures(any());
  }
}
