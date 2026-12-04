package org.oplearn.project.service.impl;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.service.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

  private final JavaMailSender mailSender;
  private final SpringTemplateEngine templateEngine;

  @Value("${spring.mail.username:}")
  private String fromEmail;

  @Override
  @Async("mailTaskExecutor")
  public void sendHtmlEmail(String to, String subject, String templateName, Map<String, Object> variables) {
    log.info("Bắt đầu gửi email ngầm tới [{}] với tiêu đề [{}]", to, subject);

    try {
      MimeMessage message = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(
          message,
          MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
          StandardCharsets.UTF_8.name()
      );

      Context context = new Context();
      if (variables != null && !variables.isEmpty()) {
        context.setVariables(variables);
      }

      String htmlContent = templateEngine.process(templateName, context);

      if (fromEmail != null && !fromEmail.isBlank()) {
        helper.setFrom(fromEmail);
      }
      helper.setTo(to);
      helper.setSubject(subject);
      helper.setText(htmlContent, true);

      mailSender.send(message);
      log.info("Gửi email thành công tới [{}]", to);
    } catch (MessagingException e) {
      log.error("Gửi email tới [{}] thất bại do lỗi giao thức Mail: {}", to, e.getMessage(), e);
    } catch (Exception e) {
      log.error("Xảy ra lỗi không mong muốn khi gửi email tới [{}]: {}", to, e.getMessage(), e);
    }
  }
}
