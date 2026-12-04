package org.oplearn.project.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Kích hoạt Transaction cho MongoDB. Lưu ý: {@code @Transactional} yêu cầu
 * MongoDB chạy chế độ Replica Set (docker-compose đã bật sẵn {@code --replSet rs0}).
 */
@Configuration
@EnableTransactionManagement
public class MongoTransactionConfig {

  @Bean
  public MongoTransactionManager mongoTransactionManager(MongoDatabaseFactory dbFactory) {
    return new MongoTransactionManager(dbFactory);
  }
}
