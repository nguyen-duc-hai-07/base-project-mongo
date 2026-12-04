package org.oplearn.project.repository.custom;

import java.time.Instant;

public interface UserRepositoryCustom {
  void softDeleteById(String id, Instant updatedAt);

  void updateLastSeenAt(String id, Instant lastSeenAt);
}
