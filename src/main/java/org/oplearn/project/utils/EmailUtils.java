package org.oplearn.project.utils;

import java.util.Set;

/**
 * Helper chuẩn hoá email để chống đăng ký hàng loạt tài khoản clone từ cùng
 * một hộp thư Gmail (bỏ dấu '.' và cắt phần '+tag' ở local-part).
 */
public final class EmailUtils {

  private static final Set<String> GMAIL_DOMAINS = Set.of("gmail.com", "googlemail.com");

  private EmailUtils() {
  }

  public static String canonicalizeEmail(String email) {
    if (email == null) {
      return null;
    }
    String normalized = email.trim().toLowerCase();
    int at = normalized.lastIndexOf('@');
    if (at <= 0 || at == normalized.length() - 1) {
      return normalized;
    }
    String local = normalized.substring(0, at);
    String domain = normalized.substring(at + 1);
    if (GMAIL_DOMAINS.contains(domain)) {
      int plus = local.indexOf('+');
      if (plus >= 0) {
        local = local.substring(0, plus);
      }
      local = local.replace(".", "");
      domain = "gmail.com";
    }
    return local + "@" + domain;
  }
}
