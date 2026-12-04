package org.oplearn.project.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;
import org.springframework.data.redis.repository.configuration.EnableRedisRepositories;

@Configuration
@EnableMongoRepositories(basePackages = "org.oplearn.project.repository")
@EnableRedisRepositories(basePackages = "org.oplearn.project.repository.redis")
public class RepositoryConfiguration {
}
