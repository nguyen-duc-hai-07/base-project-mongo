package org.oplearn.project.repository.custom;

import lombok.RequiredArgsConstructor;
import org.oplearn.project.entity.User;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/**
 * Custom MongoDB queries/partial-updates cho {@link User} dùng {@link MongoTemplate},
 * tránh để Service hoặc WebSocket handler phụ thuộc trực tiếp vào query chi tiết của MongoDB.
 */
@Repository
@RequiredArgsConstructor
public class UserRepositoryCustomImpl implements UserRepositoryCustom {

  private final MongoTemplate mongoTemplate;

  @Override
  public void softDeleteById(String id, Instant updatedAt) {
    updateUserFieldsById(
        id,
        new Update()
            .set("is_deleted", true)
            .set("updated_at", updatedAt)
    );
  }

  @Override
  public void updateLastSeenAt(String id, Instant lastSeenAt) {
    updateUserFieldsById(id, new Update().set("last_seen_at", lastSeenAt));
  }

  private void updateUserFieldsById(String id, Update update) {
    mongoTemplate.updateFirst(
        Query.query(Criteria.where("_id").is(id)),
        update,
        User.class
    );
  }
}
