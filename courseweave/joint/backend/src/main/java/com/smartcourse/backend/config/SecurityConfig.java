package com.smartcourse.backend.config;

import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.SessionTokens;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SessionTokens tokens, UserRepository users) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers.frameOptions(frameOptions -> frameOptions.disable()))
                .requestCache(AbstractHttpConfigurer::disable)
                .addFilterBefore(new TicketAuthenticationFilter(tokens, users), AnonymousAuthenticationFilter.class)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req, res, ex) -> error(res, 401, "请重新登录"))
                        .accessDeniedHandler((req, res, ex) -> error(res, 403, "无权执行该操作")))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register",
                                "/api/auth/reset-password", "/api/auth/verification-code").permitAll()
                        .requestMatchers("/api/foundation/options", "/api/kb/login", "/api/kb/register",
                                "/api/kb/me", "/api/kb/users/me", "/api/kb/logout").permitAll()
                        .requestMatchers(HttpMethod.GET,"/api/knowledge/v1/assistant/agent/context","/api/knowledge/v1/assistant/agent/drafts/*").permitAll()
                        .requestMatchers(HttpMethod.POST,"/api/knowledge/v1/assistant/agent/previews").permitAll()
                        .requestMatchers("/api/knowledge/v1/assistant/**").hasRole("TEACHER")
                        .requestMatchers("/api/teacher/**", "/api/foundation/**", "/api/questions/**",
                                "/api/papers/**", "/api/exam-papers/generate", "/api/exam-attempts/**",
                                "/api/submissions/**", "/api/ai/knowledge-extract", "/api/ai/knowledge-graph-draft",
                                "/api/ai/course-catalog-draft", "/api/ai/review", "/api/ai/results/**",
                                "/api/resources/*/tracking", "/api/qa/questions/teacher", "/api/qa/meetings/teacher")
                        .hasRole("TEACHER")
                        .requestMatchers("/api/student/**", "/api/classes/join", "/api/classes/student",
                                "/api/exam-papers/*/attempts", "/api/video-logs", "/api/videos/*/logs",
                                "/api/qa/questions/student", "/api/qa/meetings/student").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/resources/**", "/api/videos/upload",
                                "/api/tasks", "/api/tasks/*/missing-grade", "/api/tasks/*/publish-grades",
                                "/api/notifications", "/api/classes", "/api/classes/*/students").hasRole("TEACHER")
                        .requestMatchers("/api/**", "/uploads/**", "/ws/**").authenticated()
                        .anyRequest().permitAll());
        return http.build();
    }

    private void error(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":" + status + ",\"message\":\"" + message + "\"}");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
