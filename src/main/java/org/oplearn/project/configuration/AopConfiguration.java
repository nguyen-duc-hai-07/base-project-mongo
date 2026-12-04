package org.oplearn.project.configuration;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Aspect
@Configuration
public class AopConfiguration {
  @Around("@annotation(org.oplearn.project.annotation.TrackTime)")
  public Object aroundTrackTime(ProceedingJoinPoint joinPoint) throws Throwable {
    long startTime = System.currentTimeMillis();
    log.debug("Start execution: {}", joinPoint.getSignature());
    try {
      return joinPoint.proceed();
    } finally {
      long timeTaken = System.currentTimeMillis() - startTime;
      log.info("Execution time of {} is {} ms", joinPoint.getSignature(), timeTaken);
    }
  }
}
