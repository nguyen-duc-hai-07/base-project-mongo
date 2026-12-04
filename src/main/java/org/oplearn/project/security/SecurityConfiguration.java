package org.oplearn.project.security;

import lombok.RequiredArgsConstructor;
import org.oplearn.project.security.error.UnAuthenticationCustomHandler;
import org.oplearn.project.security.error.UnAuthorizationCustomHandler;
import org.oplearn.project.security.jwt.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

import static org.oplearn.project.constants.OpLearnConstants.AuthConstant.*;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfiguration {

  private final JwtAuthenticationFilter jwtAuthenticationFilter;
  private final UnAuthenticationCustomHandler unAuthenticationCustomHandler;
  private final UnAuthorizationCustomHandler unAuthorizationCustomHandler;

  @Value("${security.cors.allowed-origins:*}")
  private List<String> allowedOrigins;

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
    httpSecurity
      .csrf(AbstractHttpConfigurer::disable)
      .cors(cors -> cors.configurationSource(corsConfigurationSource()))
      .sessionManagement(session ->
        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(auth -> auth
        .requestMatchers(WHITE_LIST).permitAll()
        .requestMatchers(MATCHER_AUTH_PUBLIC_API).permitAll()
        .requestMatchers(HttpMethod.GET, HTTP_METHOD_GET_PUBLIC).permitAll()
        .requestMatchers(HttpMethod.POST, HTTP_METHOD_POST_PUBLIC).permitAll()
        .requestMatchers(HttpMethod.PUT, HTTP_METHOD_PUT_PUBLIC).permitAll()
        .requestMatchers(HttpMethod.DELETE, HTTP_METHOD_DELETE_PUBLIC).permitAll()
        .requestMatchers(HttpMethod.PATCH, HTTP_METHOD_PATCH_PUBLIC).permitAll()
        .requestMatchers(HttpMethod.GET, HTTP_METHOD_GET_ADMIN).hasRole(ROLE_ADMIN)
        .requestMatchers(HttpMethod.POST, HTTP_METHOD_POST_ADMIN).hasRole(ROLE_ADMIN)
        .requestMatchers(HttpMethod.PUT, HTTP_METHOD_PUT_ADMIN).hasRole(ROLE_ADMIN)
        .requestMatchers(HttpMethod.DELETE, HTTP_METHOD_DELETE_ADMIN).hasRole(ROLE_ADMIN)
        .requestMatchers(HttpMethod.PATCH, HTTP_METHOD_PATCH_ADMIN).hasRole(ROLE_ADMIN)
        .requestMatchers(MATCHER_ADMIN_API).hasRole(ROLE_ADMIN)
        .anyRequest().authenticated())
      .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
      .exceptionHandling(exception -> exception
        .authenticationEntryPoint(unAuthenticationCustomHandler)
        .accessDeniedHandler(unAuthorizationCustomHandler));
    return httpSecurity.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOriginPatterns(allowedOrigins);
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(List.of("*"));
    configuration.setAllowCredentials(true);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }
}
