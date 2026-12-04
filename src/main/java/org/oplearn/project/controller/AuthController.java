package org.oplearn.project.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.dto.request.ChangePasswordRequest;
import org.oplearn.project.dto.request.ForgotPasswordRequest;
import org.oplearn.project.dto.request.GoogleLoginRequest;
import org.oplearn.project.dto.request.LoginRequest;
import org.oplearn.project.dto.request.RefreshTokenRequest;
import org.oplearn.project.dto.request.RegisterRequest;
import org.oplearn.project.dto.request.ResetPasswordRequest;
import org.oplearn.project.dto.request.VerifyOtpRequest;
import org.oplearn.project.dto.response.ResponseGeneral;
import org.oplearn.project.dto.response.TokenResponse;
import org.oplearn.project.exception.InvalidRefreshTokenException;
import org.oplearn.project.security.RefreshCookieManager;
import org.oplearn.project.service.AuthService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

import static org.oplearn.project.constants.OpLearnConstants.AuthConstant.AUTHORIZATION;
import static org.oplearn.project.constants.OpLearnConstants.AuthConstant.TYPE_TOKEN;
import static org.oplearn.project.constants.OpLearnConstants.CommonConstants.SUCCESS_MESSAGE;

@RestController
@Slf4j
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService service;
  private final RefreshCookieManager cookieManager;

  @PostMapping("/login")
  public ResponseGeneral<TokenResponse> login(
      @Valid @RequestBody LoginRequest request,
      HttpServletResponse httpResponse
  ) {
    log.info("(login) username: {}", request.getUsername());
    return issueWithCookie(httpResponse, service.login(request));
  }

  @PostMapping("/refresh")
  public ResponseGeneral<TokenResponse> refresh(
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse,
      @RequestBody(required = false) RefreshTokenRequest request
  ) {
    log.info("(refresh)");
    String refreshToken = cookieManager.read(httpRequest);
    if (!StringUtils.hasText(refreshToken) && request != null) {
      refreshToken = request.getRefreshToken();
    }
    if (!StringUtils.hasText(refreshToken)) {
      throw new InvalidRefreshTokenException();
    }
    return issueWithCookie(httpResponse, service.refresh(refreshToken));
  }

  @PostMapping("/logout")
  public ResponseGeneral<Void> logout(
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse,
      @RequestBody(required = false) RefreshTokenRequest request,
      @RequestHeader(name = AUTHORIZATION, required = false) String authorizationHeader
  ) {
    log.info("(logout)");
    String refreshToken = cookieManager.read(httpRequest);
    if (!StringUtils.hasText(refreshToken) && request != null) {
      refreshToken = request.getRefreshToken();
    }
    service.logout(refreshToken, extractAccessToken(authorizationHeader));
    cookieManager.clearRefreshCookie(httpResponse);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }

  @PostMapping("/register")
  public ResponseGeneral<Void> register(@Valid @RequestBody RegisterRequest request) {
    log.info("(register) username: {}", request.getUsername());
    service.register(request);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }

  @PostMapping("/verify-otp")
  public ResponseGeneral<TokenResponse> verifyOtp(
      @Valid @RequestBody VerifyOtpRequest request,
      HttpServletResponse httpResponse
  ) {
    log.info("(verifyOtp) email: {}", request.getEmail());
    return issueWithCookie(httpResponse, service.verifyOtp(request));
  }

  @PostMapping("/forgot-password")
  public ResponseGeneral<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
    log.info("(forgotPassword) email: {}", request.getEmail());
    service.forgotPassword(request);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }

  @PostMapping("/reset-password")
  public ResponseGeneral<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
    log.info("(resetPassword) email: {}", request.getEmail());
    service.resetPassword(request);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }

  @PostMapping("/change-password")
  public ResponseGeneral<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
    log.info("(changePassword)");
    service.changePassword(request);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE);
  }

  @PostMapping("/login/google")
  public ResponseGeneral<TokenResponse> loginWithGoogle(
      @Valid @RequestBody GoogleLoginRequest request,
      HttpServletResponse httpResponse
  ) {
    log.info("(loginWithGoogle)");
    return issueWithCookie(httpResponse, service.loginWithGoogle(request));
  }

  private ResponseGeneral<TokenResponse> issueWithCookie(
      HttpServletResponse httpResponse,
      TokenResponse tokens
  ) {
    String refreshToken = tokens.getRefreshToken();
    tokens.setRefreshToken(null);
    cookieManager.addRefreshCookie(httpResponse, refreshToken);
    return ResponseGeneral.ofSuccess(SUCCESS_MESSAGE, tokens);
  }

  private String extractAccessToken(String authorizationHeader) {
    if (Objects.nonNull(authorizationHeader) && authorizationHeader.startsWith(TYPE_TOKEN)) {
      return authorizationHeader.substring(TYPE_TOKEN.length());
    }
    return null;
  }
}
