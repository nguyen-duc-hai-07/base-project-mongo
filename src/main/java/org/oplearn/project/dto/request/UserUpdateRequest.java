package org.oplearn.project.dto.request;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import jakarta.validation.constraints.Email;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.oplearn.project.enums.UserRole;
import org.oplearn.project.enums.UserStatus;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class UserUpdateRequest {
  private String fullName;

  private String username;

  private String phoneNumber;

  @Email(message = "user.email.invalid")
  private String email;

  private UserRole role;

  private UserStatus status;

  private String avatarUrl;

  private String avatarKey;
}
