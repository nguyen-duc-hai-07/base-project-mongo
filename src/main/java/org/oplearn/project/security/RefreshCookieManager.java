package org.oplearn.project.security;

import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class RefreshCookieManager {

  public static final String COOKIE_NAME = "refresh_token";
  private static final String COOKIE_PATH = "/api/v1/auth";

  @Value("${app.auth.cookie.secure:false}")
  private boolean secure;

  @Value("${app.auth.cookie.same-site:Lax}")
  private String sameSite;

  @Value("${security.jwt.refresh-expiration-ms}")
  private long refreshExpirationMs;

  @PostConstruct
  void warnInsecureCookie() {
    if (!secure) {
      log.warn("(auth.cookie) SECURE=false — refresh_token đi qua HTTP thuần. "
          + "Chỉ chấp nhận ở local dev; PROD BẮT BUỘC set AUTH_COOKIE_SECURE=true.");
    }
    if ("None".equalsIgnoreCase(sameSite) && !secure) {
      log.error("(auth.cookie) SameSite=None mà Secure=false — trình duyệt sẽ từ chối cookie refresh.");
    }
  }

  public String read(HttpServletRequest request) {
    if (request == null || request.getCookies() == null) {
      return null;
    }
    for (Cookie c : request.getCookies()) {
      if (COOKIE_NAME.equals(c.getName())) {
        String v = c.getValue();
        return (v == null || v.isBlank()) ? null : v;
      }
    }
    return null;
  }

  public String buildSetCookie(String refreshToken) {
    return ResponseCookie.from(COOKIE_NAME, refreshToken)
        .httpOnly(true)
        .secure(secure)
        .path(COOKIE_PATH)
        .maxAge(refreshExpirationMs / 1000)
        .sameSite(sameSite)
        .build()
        .toString();
  }

  public String buildClearCookie() {
    return ResponseCookie.from(COOKIE_NAME, "")
        .httpOnly(true)
        .secure(secure)
        .path(COOKIE_PATH)
        .maxAge(0)
        .sameSite(sameSite)
        .build()
        .toString();
  }

  public void addRefreshCookie(HttpServletResponse response, String refreshToken) {
    response.addHeader(HttpHeaders.SET_COOKIE, buildSetCookie(refreshToken));
  }

  public void clearRefreshCookie(HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, buildClearCookie());
  }
}
