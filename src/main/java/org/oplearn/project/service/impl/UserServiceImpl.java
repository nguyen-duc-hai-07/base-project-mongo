package org.oplearn.project.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.oplearn.project.constants.OpLearnConstants.VariableConstant;
import org.oplearn.project.dto.request.UserRequest;
import org.oplearn.project.dto.request.UserUpdateRequest;
import org.oplearn.project.dto.response.PageResponse;
import org.oplearn.project.dto.response.UserResponse;
import org.oplearn.project.entity.User;
import org.oplearn.project.enums.AuthProvider;
import org.oplearn.project.enums.UserRole;
import org.oplearn.project.enums.UserStatus;
import org.oplearn.project.exception.EmailAlreadyExistedException;
import org.oplearn.project.exception.NameChangeCooldownException;
import org.oplearn.project.exception.ProtectedAccountException;
import org.oplearn.project.exception.UserNotFoundException;
import org.oplearn.project.exception.UserUnauthorizedException;
import org.oplearn.project.exception.UsernameAlreadyExistedException;
import org.oplearn.project.repository.UserRepository;
import org.oplearn.project.service.UserService;
import org.oplearn.project.utils.EmailUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
  private static final Set<String> PROTECTED_USERNAMES = Set.of("admin", "superadmin");
  private static final Duration NAME_CHANGE_COOLDOWN = Duration.ofDays(7);

  private final UserRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final S3StorageService s3StorageService;
  private final Clock clock;

  @Override
  public UserResponse create(UserRequest request) {
    log.info("(create) username: {}", request.getUsername());

    if (repository.existsByUsernameAndIsDeletedFalse(request.getUsername())) {
      throw new UsernameAlreadyExistedException();
    }

    String canonicalEmail = EmailUtils.canonicalizeEmail(request.getEmail());
    ensureEmailAvailable(request.getEmail(), canonicalEmail);

    AuthProvider provider = request.getAuthProvider() != null ? request.getAuthProvider() : AuthProvider.LOCAL;
    User user = User.builder()
        .fullName(request.getFullName())
        .username(request.getUsername())
        .password(passwordEncoder.encode(request.getPassword()))
        .phoneNumber(request.getPhoneNumber())
        .email(request.getEmail())
        .canonicalEmail(canonicalEmail)
        .avatarUrl(request.getAvatarUrl())
        .avatarKey(request.getAvatarKey())
        .usernameChanges(0)
        .role(request.getRole() != null ? request.getRole() : UserRole.USER)
        .provider(provider)
        .status(request.getStatus() != null ? request.getStatus() : UserStatus.ACTIVE)
        .build();

    return UserResponse.from(repository.save(user));
  }

  @Override
  public UserResponse update(UserUpdateRequest request, String id) {
    log.info("(update) id: {}", id);

    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    User currentUser = repository.findByUsernameAndIsDeletedFalse(authentication.getName())
        .orElseThrow(UserNotFoundException::new);

    boolean isAdmin = authentication.getAuthorities().stream()
        .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    boolean isSelf = currentUser.getId().equals(id);

    if (!isAdmin && !isSelf) {
      log.warn("(update) user {} not authorized to update user {}", currentUser.getId(), id);
      throw new UserUnauthorizedException();
    }

    User user = repository.findByIdAndIsDeletedFalse(id)
        .orElseThrow(UserNotFoundException::new);

    if (isProtectedAccount(user.getUsername()) && !isSelf) {
      log.warn("(update) protected account {} chỉ chính chủ được sửa", user.getUsername());
      throw new ProtectedAccountException();
    }

    if (StringUtils.hasText(request.getUsername())
        && !Objects.equals(user.getUsername(), request.getUsername())) {
      if (repository.existsByUsernameAndIsDeletedFalse(request.getUsername())) {
        throw new UsernameAlreadyExistedException();
      }
      user.setUsername(request.getUsername());
      user.setUsernameChanges((user.getUsernameChanges() == null ? 0 : user.getUsernameChanges()) + 1);
    }

    if (StringUtils.hasText(request.getEmail())
        && !Objects.equals(user.getEmail(), request.getEmail())) {
      String canonicalEmail = EmailUtils.canonicalizeEmail(request.getEmail());
      ensureEmailAvailable(request.getEmail(), canonicalEmail);
      user.setEmail(request.getEmail());
      user.setCanonicalEmail(canonicalEmail);
    }

    if (StringUtils.hasText(request.getFullName())
        && !Objects.equals(user.getFullName(), request.getFullName())) {
      Instant now = clock.instant();
      if (!isAdmin && user.getNameChangedAt() != null
          && now.isBefore(user.getNameChangedAt().plus(NAME_CHANGE_COOLDOWN))) {
        throw new NameChangeCooldownException();
      }
      user.setFullName(request.getFullName());
      user.setNameChangedAt(now);
    }

    if (request.getPhoneNumber() != null) {
      user.setPhoneNumber(request.getPhoneNumber());
    }
    if (request.getAvatarUrl() != null) {
      user.setAvatarUrl(request.getAvatarUrl());
    }

    String oldAvatarKey = null;
    if (request.getAvatarKey() != null && !Objects.equals(user.getAvatarKey(), request.getAvatarKey())) {
      oldAvatarKey = user.getAvatarKey();
      user.setAvatarKey(request.getAvatarKey());
    }

    if (request.getRole() != null && isAdmin) {
      user.setRole(request.getRole());
    }
    if (request.getStatus() != null && isAdmin) {
      user.setStatus(request.getStatus());
    }

    User saved = repository.save(user);
    deleteOldAvatarQuietly(oldAvatarKey);
    return UserResponse.from(saved);
  }

  @Override
  public PageResponse<UserResponse> list(String keyword, int size, int page, boolean isAll) {
    Pageable pageable = isAll
        ? PageRequest.of(0, VariableConstant.MAX_ALL_SIZE)
        : PageRequest.of(page, size);

    Page<User> users = StringUtils.hasText(keyword)
        ? repository.search(Pattern.quote(keyword.trim()), pageable)
        : repository.findAllByIsDeletedFalse(pageable);

    return PageResponse.of(
        users.map(UserResponse::from).getContent(),
        (int) users.getTotalElements()
    );
  }

  @Override
  public UserResponse detail(String id) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    User currentUser = repository.findByUsernameAndIsDeletedFalse(authentication.getName())
        .orElseThrow(UserNotFoundException::new);
    boolean isAdmin = authentication.getAuthorities().stream()
        .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    if (!isAdmin && !currentUser.getId().equals(id)) {
      log.warn("(detail) user {} not authorized to view user {}", currentUser.getId(), id);
      throw new UserUnauthorizedException();
    }

    return repository.findByIdAndIsDeletedFalse(id)
        .map(UserResponse::from)
        .orElseThrow(UserNotFoundException::new);
  }

  @Override
  public void delete(String id) {
    User user = repository.findByIdAndIsDeletedFalse(id)
        .orElseThrow(UserNotFoundException::new);
    if (isProtectedAccount(user.getUsername())) {
      log.warn("(delete) từ chối xoá tài khoản bảo vệ {}", user.getUsername());
      throw new ProtectedAccountException();
    }

    repository.softDeleteById(id, clock.instant());
  }

  @Override
  public User getUsernameOrThrow(String username) {
    return repository.findByUsernameAndIsDeletedFalse(username)
        .orElseThrow(UserNotFoundException::new);
  }

  @Override
  public User getAvailableUserAndThrow(String id) {
    return repository.findByIdAndIsDeletedFalse(id)
        .orElseThrow(UserNotFoundException::new);
  }

  @Override
  public void updateLastSeenAt(String userId) {
    if (StringUtils.hasText(userId)) {
      repository.updateLastSeenAt(userId, clock.instant());
    }
  }

  private void ensureEmailAvailable(String rawEmail, String canonicalEmail) {
    if (StringUtils.hasText(rawEmail) && repository.existsByEmailAndIsDeletedFalse(rawEmail)) {
      throw new EmailAlreadyExistedException();
    }
    if (StringUtils.hasText(canonicalEmail) && repository.existsByCanonicalEmailAndIsDeletedFalse(canonicalEmail)) {
      throw new EmailAlreadyExistedException();
    }
  }

  private void deleteOldAvatarQuietly(String oldAvatarKey) {
    if (!StringUtils.hasText(oldAvatarKey)) {
      return;
    }
    try {
      s3StorageService.deleteFile(oldAvatarKey);
    } catch (Exception e) {
      log.warn("(deleteOldAvatarQuietly) không thể xoá avatar cũ [{}]: {}", oldAvatarKey, e.getMessage());
    }
  }

  private boolean isProtectedAccount(String username) {
    return username != null && PROTECTED_USERNAMES.contains(username.toLowerCase());
  }
}
