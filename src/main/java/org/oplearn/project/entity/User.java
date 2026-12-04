package org.oplearn.project.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;
import org.oplearn.project.enums.AuthProvider;
import org.oplearn.project.enums.UserRole;
import org.oplearn.project.enums.UserStatus;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Transient;
import org.springframework.data.domain.Persistable;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

@Document(collection = "users")
@CompoundIndexes({
    // Email chỉ unique khi tồn tại kiểu string — cho phép tài khoản seed để email null.
    @CompoundIndex(
        name = "email_unique_partial",
        def = "{'email': 1}",
        unique = true,
        partialFilter = "{ 'email': { '$type': 'string' } }"
    ),
    @CompoundIndex(
        name = "idx_users_auth_provider",
        def = "{'auth_provider': 1, 'provider_id': 1}"
    )
})
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ToString(exclude = "password")
public class User implements Persistable<String> {
  @Id
  private String id;
  @Field("full_name")
  private String fullName;

  @Field("avatar_url")
  private String avatarUrl;

  /** Object key trên S3/RustFS để xoá ảnh cũ khi user thay avatar mới. */
  @Field("avatar_key")
  private String avatarKey;

  @Indexed(unique = true, sparse = true)
  @Field("username")
  private String username;

  @JsonIgnore
  @Field("password")
  private String password;

  @Field("phone_number")
  private String phoneNumber;

  @Field("email")
  private String email;

  /** Email chuẩn hoá (bỏ dấu '.' và '+tag' với Gmail) để chống tạo clone từ 1 hộp thư. */
  @Indexed
  @Field("canonical_email")
  private String canonicalEmail;

  @Field("username_changes")
  @Builder.Default
  private Integer usernameChanges = 0;

  /** Mốc đổi họ tên gần nhất (dùng giới hạn đổi tên 1 lần / 7 ngày). */
  @Field("name_changed_at")
  private Instant nameChangedAt;

  /** Thời điểm ngắt phiên WebSocket cuối cùng — hiển thị "Online lần cuối...". */
  @Field("last_seen_at")
  private Instant lastSeenAt;

  @Field("role")
  @Builder.Default
  private UserRole role = UserRole.USER;

  @Field("auth_provider")
  @Builder.Default
  private AuthProvider provider = AuthProvider.LOCAL;

  @Field("provider_id")
  private String providerId;

  @Field("status")
  @Builder.Default
  private UserStatus status = UserStatus.ACTIVE;

  @Field("is_deleted")
  @Builder.Default
  private Boolean isDeleted = Boolean.FALSE;

  @CreatedBy
  @Field("created_by")
  private String createdBy;

  @CreatedDate
  @Field("created_at")
  private Instant createdAt;

  @LastModifiedBy
  @Field("updated_by")
  private String updatedBy;

  @LastModifiedDate
  @Field("updated_at")
  private Instant updatedAt;

  @Transient
  @JsonIgnore
  @Builder.Default
  private boolean freshlyCreated = false;

  public void markAsNew() {
    this.freshlyCreated = true;
  }

  @JsonIgnore
  @Override
  public boolean isNew() {
    return freshlyCreated || id == null;
  }
}
