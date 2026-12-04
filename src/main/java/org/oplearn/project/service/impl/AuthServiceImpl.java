package org.oplearn.project.service.impl;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.dto.request.ChangePasswordRequest;
import org.oplearn.project.dto.request.ForgotPasswordRequest;
import org.oplearn.project.dto.request.GoogleLoginRequest;
import org.oplearn.project.dto.request.LoginRequest;
import org.oplearn.project.dto.request.PendingRegisterData;
import org.oplearn.project.dto.request.RegisterRequest;
import org.oplearn.project.dto.request.ResetPasswordRequest;
import org.oplearn.project.dto.request.VerifyOtpRequest;
import org.oplearn.project.dto.response.TokenResponse;
import org.oplearn.project.entity.User;
import org.oplearn.project.enums.AuthProvider;
import org.oplearn.project.enums.UserRole;
import org.oplearn.project.enums.UserStatus;
import org.oplearn.project.event.auth.UserRegisteredEvent;
import org.oplearn.project.exception.EmailAlreadyExistedException;
import org.oplearn.project.exception.IncorrectOldPasswordException;
import org.oplearn.project.exception.InvalidCredentialException;
import org.oplearn.project.exception.InvalidOtpException;
import org.oplearn.project.exception.InvalidRefreshTokenException;
import org.oplearn.project.exception.OtpExpiredException;
import org.oplearn.project.exception.PasswordNotSetException;
import org.oplearn.project.exception.SameAsOldPasswordException;
import org.oplearn.project.exception.TooManyAttemptsException;
import org.oplearn.project.exception.UserNotFoundException;
import org.oplearn.project.exception.UserUnauthorizedException;
import org.oplearn.project.exception.UsernameAlreadyExistedException;
import org.oplearn.project.repository.UserRepository;
import org.oplearn.project.repository.redis.OtpRedisRepository;
import org.oplearn.project.repository.redis.PasswordAttemptRedisRepository;
import org.oplearn.project.repository.redis.TokenRedisRepository;
import org.oplearn.project.security.jwt.JwtTokenProvider;
import org.oplearn.project.service.AuthService;
import org.oplearn.project.service.EmailService;
import org.oplearn.project.utils.EmailUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.oplearn.project.constants.OpLearnConstants.AuthConstant.TYPE_TOKEN;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  @Value("${google.client-id:}")
  private String googleClientId;

  private final UserRepository userRepository;
  private final TokenRedisRepository tokenRedisRepository;
  private final OtpRedisRepository otpRedisRepository;
  private final PasswordAttemptRedisRepository passwordAttemptRedisRepository;
  private final EmailService emailService;
  private final JwtTokenProvider jwtTokenProvider;
  private final PasswordEncoder passwordEncoder;
  private final ApplicationEventPublisher eventPublisher;

  @Override
  public TokenResponse login(LoginRequest request) {
    String attemptKey = passwordAttemptRedisRepository.loginKey(request.getUsername());
    ensureNotLocked(attemptKey);

    User user = userRepository.findByUsernameAndIsDeletedFalse(request.getUsername()).orElse(null);
    if (user == null) {
      passwordAttemptRedisRepository.recordFailure(attemptKey);
      throw new InvalidCredentialException();
    }

    if (user.getStatus() == UserStatus.INACTIVE) {
      throw new UserUnauthorizedException();
    }

    if (!StringUtils.hasText(user.getPassword())
        || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
      passwordAttemptRedisRepository.recordFailure(attemptKey);
      throw new InvalidCredentialException();
    }

    passwordAttemptRedisRepository.clearFailures(attemptKey);
    return issueTokens(user);
  }

  @Override
  public void register(RegisterRequest request) {
    if (userRepository.existsByUsernameAndIsDeletedFalse(request.getUsername())) {
      throw new UsernameAlreadyExistedException();
    }
    String canonicalEmail = EmailUtils.canonicalizeEmail(request.getEmail());
    ensureEmailAvailable(request.getEmail(), canonicalEmail);

    String otpCode = generateOtpCode();
    PendingRegisterData pendingData = PendingRegisterData.builder()
        .fullName(request.getFullName())
        .username(request.getUsername())
        .email(request.getEmail())
        .phoneNumber(request.getPhoneNumber())
        .encodedPassword(passwordEncoder.encode(request.getPassword()))
        .otpCode(otpCode)
        .build();

    otpRedisRepository.savePendingRegistration(request.getEmail(), pendingData, Duration.ofMinutes(5));

    String recipientName = StringUtils.hasText(request.getFullName())
        ? request.getFullName()
        : request.getUsername();
    emailService.sendHtmlEmail(
        request.getEmail(),
        "Mã xác thực tài khoản OTP",
        "mail/register-otp-email",
        Map.of("recipientName", recipientName, "otpCode", otpCode)
    );
  }

  @Override
  public TokenResponse verifyOtp(VerifyOtpRequest request) {
    PendingRegisterData pendingData = otpRedisRepository.getPendingRegistration(request.getEmail())
        .orElseThrow(OtpExpiredException::new);

    if (!pendingData.getOtpCode().equals(request.getOtp())) {
      throw new InvalidOtpException();
    }

    if (userRepository.existsByUsernameAndIsDeletedFalse(pendingData.getUsername())) {
      throw new UsernameAlreadyExistedException();
    }
    String canonicalEmail = EmailUtils.canonicalizeEmail(pendingData.getEmail());
    ensureEmailAvailable(pendingData.getEmail(), canonicalEmail);

    User user = User.builder()
        .fullName(pendingData.getFullName())
        .username(pendingData.getUsername())
        .email(pendingData.getEmail())
        .canonicalEmail(canonicalEmail)
        .phoneNumber(pendingData.getPhoneNumber())
        .password(pendingData.getEncodedPassword())
        .usernameChanges(0)
        .role(UserRole.USER)
        .provider(AuthProvider.LOCAL)
        .status(UserStatus.ACTIVE)
        .build();

    user = userRepository.save(user);
    otpRedisRepository.deletePendingRegistration(request.getEmail());

    eventPublisher.publishEvent(UserRegisteredEvent.from(user));

    return issueTokens(user);
  }

  @Override
  public void forgotPassword(ForgotPasswordRequest request) {
    String canonicalEmail = EmailUtils.canonicalizeEmail(request.getEmail());
    User user = userRepository.findByEmailAndIsDeletedFalse(request.getEmail())
        .or(() -> userRepository.findByCanonicalEmailAndIsDeletedFalse(canonicalEmail))
        .orElseThrow(UserNotFoundException::new);

    String otpCode = generateOtpCode();
    otpRedisRepository.saveForgotPasswordOtp(request.getEmail(), otpCode, Duration.ofMinutes(5));

    emailService.sendHtmlEmail(
        request.getEmail(),
        "Yêu cầu đặt lại mật khẩu",
        "mail/forgot-password-email",
        Map.of("recipientName", user.getUsername(), "otpCode", otpCode)
    );
  }

  @Override
  public void resetPassword(ResetPasswordRequest request) {
    String savedOtp = otpRedisRepository.getForgotPasswordOtp(request.getEmail())
        .orElseThrow(OtpExpiredException::new);

    if (!savedOtp.equals(request.getOtp())) {
      throw new InvalidOtpException();
    }

    String canonicalEmail = EmailUtils.canonicalizeEmail(request.getEmail());
    User user = userRepository.findByEmailAndIsDeletedFalse(request.getEmail())
        .or(() -> userRepository.findByCanonicalEmailAndIsDeletedFalse(canonicalEmail))
        .orElseThrow(UserNotFoundException::new);

    user.setPassword(passwordEncoder.encode(request.getNewPassword()));
    userRepository.save(user);

    otpRedisRepository.deleteForgotPasswordOtp(request.getEmail());
  }

  @Override
  public void changePassword(ChangePasswordRequest request) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || "anonymousUser".equals(authentication.getName())) {
      throw new UserUnauthorizedException();
    }

    User user = userRepository.findByUsernameAndIsDeletedFalse(authentication.getName())
        .orElseThrow(UserNotFoundException::new);

    if (!StringUtils.hasText(user.getPassword())) {
      throw new PasswordNotSetException();
    }

    String attemptKey = passwordAttemptRedisRepository.changePasswordKey(user.getId());
    ensureNotLocked(attemptKey);

    if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
      passwordAttemptRedisRepository.recordFailure(attemptKey);
      throw new IncorrectOldPasswordException();
    }

    passwordAttemptRedisRepository.clearFailures(attemptKey);

    if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
      throw new SameAsOldPasswordException();
    }

    user.setPassword(passwordEncoder.encode(request.getNewPassword()));
    userRepository.save(user);
  }

  private void ensureNotLocked(String attemptKey) {
    if (passwordAttemptRedisRepository.isLocked(attemptKey)) {
      long seconds = passwordAttemptRedisRepository.getRemainingLockSeconds(attemptKey);
      throw new TooManyAttemptsException().addParam("seconds", String.valueOf(seconds));
    }
  }

  @Override
  public TokenResponse refresh(String refreshToken) {
    Claims claims = parseRefreshTokenClaims(refreshToken);

    String userId = tokenRedisRepository.findUserIdByRefreshToken(claims.getId())
        .orElseThrow(InvalidRefreshTokenException::new);

    User user = userRepository.findByIdAndIsDeletedFalse(userId)
        .orElseThrow(InvalidRefreshTokenException::new);

    if (user.getStatus() == UserStatus.INACTIVE) {
      throw new UserUnauthorizedException();
    }

    tokenRedisRepository.deleteRefreshToken(claims.getId());
    return issueTokens(user);
  }

  @Override
  public void logout(String refreshToken, String accessToken) {
    if (StringUtils.hasText(refreshToken)) {
      try {
        Claims claims = parseRefreshTokenClaims(refreshToken);
        tokenRedisRepository.deleteRefreshToken(claims.getId());
      } catch (InvalidRefreshTokenException ex) {
        log.warn("(logout) skip invalid refresh token");
      }
    }

    if (StringUtils.hasText(accessToken)) {
      blacklistAccessToken(accessToken);
    }
  }

  @Override
  public TokenResponse loginWithGoogle(GoogleLoginRequest request) {
    GoogleIdToken.Payload payload = verifyGoogleToken(request.getToken());
    String email = payload.getEmail();
    String canonicalEmail = EmailUtils.canonicalizeEmail(email);
    String googleUserId = payload.getSubject();
    String name = (String) payload.get("name");
    String picture = (String) payload.get("picture");

    User user = userRepository.findByProviderAndProviderIdAndIsDeletedFalse(AuthProvider.GOOGLE, googleUserId)
        .or(() -> userRepository.findByEmailAndIsDeletedFalse(email))
        .or(() -> StringUtils.hasText(canonicalEmail)
            ? userRepository.findByCanonicalEmailAndIsDeletedFalse(canonicalEmail)
            : java.util.Optional.empty())
        .orElseGet(() -> {
          String username = generateUniqueUsername(email);
          User newUser = User.builder()
              .fullName(StringUtils.hasText(name) ? name : username)
              .avatarUrl(picture)
              .username(username)
              .email(email)
              .canonicalEmail(canonicalEmail)
              .usernameChanges(0)
              .role(UserRole.USER)
              .provider(AuthProvider.GOOGLE)
              .providerId(googleUserId)
              .status(UserStatus.ACTIVE)
              .build();
          return userRepository.save(newUser);
        });

    if (user.getStatus() == UserStatus.INACTIVE) {
      throw new UserUnauthorizedException();
    }
    return issueTokens(user);
  }

  private void ensureEmailAvailable(String rawEmail, String canonicalEmail) {
    if (StringUtils.hasText(rawEmail) && userRepository.existsByEmailAndIsDeletedFalse(rawEmail)) {
      throw new EmailAlreadyExistedException();
    }
    if (StringUtils.hasText(canonicalEmail)
        && userRepository.existsByCanonicalEmailAndIsDeletedFalse(canonicalEmail)) {
      throw new EmailAlreadyExistedException();
    }
  }

  private GoogleIdToken.Payload verifyGoogleToken(String idTokenString) {
    try {
      GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
          new NetHttpTransport(), GsonFactory.getDefaultInstance())
          .setAudience(List.of(googleClientId))
          .build();

      GoogleIdToken idToken = verifier.verify(idTokenString);
      if (idToken == null) {
        throw new InvalidCredentialException();
      }
      return idToken.getPayload();
    } catch (Exception e) {
      log.error("(verifyGoogleToken) error: {}", e.getMessage());
      throw new InvalidCredentialException();
    }
  }

  private String generateUniqueUsername(String email) {
    String baseUsername = (email != null && email.contains("@"))
        ? email.substring(0, email.indexOf("@")).replaceAll("[^a-zA-Z0-9_.]", "")
        : "google_user";

    if (baseUsername.length() > 40) {
      baseUsername = baseUsername.substring(0, 40);
    }

    String username = baseUsername;
    int suffix = 1;
    while (userRepository.existsByUsernameAndIsDeletedFalse(username)) {
      username = baseUsername + "_" + suffix++;
    }
    return username;
  }

  private Claims parseRefreshTokenClaims(String refreshToken) {
    try {
      Claims claims = jwtTokenProvider.parseClaims(refreshToken);
      if (!jwtTokenProvider.isRefreshToken(claims) || !StringUtils.hasText(claims.getId())) {
        throw new InvalidRefreshTokenException();
      }
      return claims;
    } catch (JwtException | IllegalArgumentException ex) {
      log.warn("(parseRefreshTokenClaims) invalid refresh token: {}", ex.getMessage());
      throw new InvalidRefreshTokenException();
    }
  }

  private void blacklistAccessToken(String accessToken) {
    try {
      Claims claims = jwtTokenProvider.parseClaims(accessToken);
      Duration remainingTtl = Duration.between(Instant.now(), claims.getExpiration().toInstant());
      tokenRedisRepository.blacklistAccessToken(claims.getId(), remainingTtl);
    } catch (JwtException | IllegalArgumentException ex) {
      log.warn("(blacklistAccessToken) skip invalid access token: {}", ex.getMessage());
    }
  }

  private TokenResponse issueTokens(User user) {
    String accessToken = jwtTokenProvider.generateAccessToken(
        user.getUsername(), user.getId(), List.of(user.getRole().name()));
    String refreshToken = jwtTokenProvider.generateRefreshToken(user.getUsername());

    String refreshTokenId = jwtTokenProvider.parseClaims(refreshToken).getId();
    tokenRedisRepository.saveRefreshToken(
        refreshTokenId,
        user.getId(),
        Duration.ofMillis(jwtTokenProvider.getRefreshExpirationMs())
    );

    return TokenResponse.of(
        accessToken,
        refreshToken,
        TYPE_TOKEN.trim(),
        jwtTokenProvider.getExpirationMs() / 1000
    );
  }

  private String generateOtpCode() {
    return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
  }
}
