package org.oplearn.project.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Component
@RequiredArgsConstructor
public class EchoWebSocketHandler extends TextWebSocketHandler {

  private final ObjectMapper objectMapper;
  private final UserRepository userRepository;

  private final List<WebSocketSession> sessions = new CopyOnWriteArrayList<>();
  private final Map<String, Set<WebSocketSession>> userSessions = new ConcurrentHashMap<>();

  @Override
  public void afterConnectionEstablished(WebSocketSession session) {
    sessions.add(session);

    String userId = extractUserId(session);
    if (userId != null) {
      userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(session);
      log.info("[WebSocket] User {} kết nối (sessionId = {}). Tổng session: {}",
          userId, session.getId(), userSessions.get(userId).size());
    } else {
      log.info("[WebSocket] Khách vãng lai kết nối (sessionId = {})", session.getId());
    }

    log.info("[WebSocket] Tổng số client online: {}", sessions.size());
    broadcastOnlineCount();
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
    String userId = extractUserId(session);
    String username = (String) session.getAttributes().get("username");

    if (userId == null || username == null) {
      String errorJson = objectMapper.writeValueAsString(Map.of(
          "action", "ERROR",
          "message", "Bạn cần đăng nhập tài khoản để gửi tin nhắn!"
      ));
      session.sendMessage(new TextMessage(errorJson));
      return;
    }

    String chatPayload = objectMapper.writeValueAsString(Map.of(
        "action", "GLOBAL_CHAT",
        "senderId", userId,
        "senderName", username,
        "content", message.getPayload(),
        "timestamp", System.currentTimeMillis()
    ));

    TextMessage textMessage = new TextMessage(chatPayload);
    for (WebSocketSession s : sessions) {
      if (s.isOpen()) {
        s.sendMessage(textMessage);
      }
    }
  }

  @Override
  public void handleTransportError(WebSocketSession session, Throwable exception) {
    log.warn("[WebSocket] Lỗi transport session {}: {}", session.getId(), exception.getMessage());
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    sessions.remove(session);

    String userId = extractUserId(session);
    if (userId != null) {
      Set<WebSocketSession> userSessionSet = userSessions.get(userId);
      if (userSessionSet != null) {
        userSessionSet.remove(session);
        if (userSessionSet.isEmpty()) {
          userSessions.remove(userId);
          recordLastSeenQuietly(userId);
        }
      }
      int remaining = userSessions.get(userId) != null ? userSessions.get(userId).size() : 0;
      log.info("[WebSocket] User {} ngắt kết nối session {}. Còn lại {} session.",
          userId, session.getId(), remaining);
    } else {
      log.info("[WebSocket] Khách vãng lai ngắt kết nối session {}", session.getId());
    }

    broadcastOnlineCount();
  }

  public void sendToUser(String targetUserId, String action, Map<String, Object> data) {
    if (targetUserId == null || targetUserId.isBlank()) {
      return;
    }
    Set<WebSocketSession> targetSessions = userSessions.get(targetUserId);
    if (targetSessions == null || targetSessions.isEmpty()) {
      return;
    }

    try {
      String json = buildPayload(action, data);
      TextMessage textMessage = new TextMessage(json);
      for (WebSocketSession session : targetSessions) {
        if (session.isOpen()) {
          try {
            session.sendMessage(textMessage);
          } catch (IOException e) {
            log.error("[WebSocket] Lỗi gửi tin tới session {} của user {}: {}",
                session.getId(), targetUserId, e.getMessage());
          }
        }
      }
    } catch (Exception e) {
      log.error("[WebSocket] Lỗi serialize gói tin gửi tới user {}: {}", targetUserId, e.getMessage(), e);
    }
  }

  public boolean isUserOnline(String userId) {
    if (userId == null) {
      return false;
    }
    Set<WebSocketSession> set = userSessions.get(userId);
    return set != null && !set.isEmpty();
  }

  public void broadcastOnlineCount() {
    broadcast("ONLINE_COUNT", Map.of("onlineCount", sessions.size()));
  }

  public void broadcast(String action, Map<String, Object> data) {
    if (sessions.isEmpty()) {
      return;
    }

    try {
      TextMessage textMessage = new TextMessage(buildPayload(action, data));
      for (WebSocketSession session : sessions) {
        if (session.isOpen()) {
          try {
            session.sendMessage(textMessage);
          } catch (IOException e) {
            log.error("[WebSocket] Lỗi gửi thông báo tới session {}: {}", session.getId(), e.getMessage());
          }
        }
      }
    } catch (Exception e) {
      log.error("[WebSocket] Lỗi serialize thông báo: {}", e.getMessage(), e);
    }
  }

  private String buildPayload(String action, Map<String, Object> data) throws Exception {
    Map<String, Object> messageMap = new HashMap<>();
    if (data != null) {
      messageMap.putAll(data);
    }
    messageMap.put("action", action);
    messageMap.put("timestamp", System.currentTimeMillis());
    return objectMapper.writeValueAsString(messageMap);
  }

  private void recordLastSeenQuietly(String userId) {
    try {
      userRepository.updateLastSeenAt(userId, Instant.now());
    } catch (Exception e) {
      log.warn("[WebSocket] Không thể cập nhật last_seen_at cho user {}: {}", userId, e.getMessage());
    }
  }

  private String extractUserId(WebSocketSession session) {
    Object userIdObj = session.getAttributes().get("userId");
    return userIdObj != null ? userIdObj.toString() : null;
  }
}
