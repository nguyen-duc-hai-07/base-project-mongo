package org.oplearn.project.repository;

import org.oplearn.project.entity.User;
import org.oplearn.project.enums.AuthProvider;
import org.oplearn.project.repository.custom.UserRepositoryCustom;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String>, UserRepositoryCustom {
  Optional<User> findByIdAndIsDeletedFalse(String id);

  Optional<User> findByUsernameAndIsDeletedFalse(String username);

  Optional<User> findByEmailAndIsDeletedFalse(String email);

  Optional<User> findByCanonicalEmailAndIsDeletedFalse(String canonicalEmail);

  Optional<User> findByProviderAndProviderIdAndIsDeletedFalse(AuthProvider provider, String providerId);

  boolean existsByUsernameAndIsDeletedFalse(String username);

  boolean existsByEmailAndIsDeletedFalse(String email);

  boolean existsByCanonicalEmailAndIsDeletedFalse(String canonicalEmail);

  Page<User> findAllByIsDeletedFalse(Pageable pageable);

  @Query("{ 'is_deleted': false, '$or': [ "
      + "{ 'username': { '$regex': ?0, '$options': 'i' } }, "
      + "{ 'full_name': { '$regex': ?0, '$options': 'i' } }, "
      + "{ 'email': { '$regex': ?0, '$options': 'i' } } "
      + "] }")
  Page<User> search(String keyword, Pageable pageable);
}
