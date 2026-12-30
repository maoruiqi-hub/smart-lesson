package com.neu.CoursePlatform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.neu.CoursePlatform.entity.Student;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Configures the integration cookie and guards linked game requests. */
@Configuration
public class CourseWeaveWebConfig implements WebMvcConfigurer {
    private static final Logger guardLog = LoggerFactory.getLogger(CourseWeaveWebConfig.class);

    private final CourseWeaveIntegrationService service;
    private final ObjectMapper objectMapper;
    private final CourseWeaveIntegrationProperties properties;

    public CourseWeaveWebConfig(CourseWeaveIntegrationService service,
                                ObjectMapper objectMapper,
                                CourseWeaveIntegrationProperties properties) {
        this.service = service;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new CourseWeaveSessionGuard(service, objectMapper, properties))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/integration/**",
                        "/api/students/login",
                        "/api/students/register",
                        "/api/teachers/login",
                        "/api/teachers/register",
                        "/api/session/logout"
                );
    }

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> courseWeaveSessionCookieCustomizer(
            CourseWeaveIntegrationProperties properties,
            @Value("${server.servlet.context-path:/practical-training}") String contextPath) {
        String cookiePath = contextPath == null || contextPath.isBlank() ? "/practical-training" : contextPath;
        return factory -> {
            if (!properties.isEnabled()) {
                return;
            }
            factory.addContextCustomizers(context -> {
                context.setSessionCookieName("CAMP_SESSION");
                context.setSessionCookiePath(cookiePath);
                context.setSessionCookiePathUsesTrailingSlash(false);
                context.setUseHttpOnly(true);
                org.apache.tomcat.util.http.Rfc6265CookieProcessor processor =
                        new org.apache.tomcat.util.http.Rfc6265CookieProcessor();
                processor.setSameSiteCookies("Lax");
                context.setCookieProcessor(processor);
            });
        };
    }

    static final class CourseWeaveSessionGuard implements HandlerInterceptor {
        private final CourseWeaveIntegrationService service;
        private final ObjectMapper objectMapper;
        private final CourseWeaveIntegrationProperties properties;

        CourseWeaveSessionGuard(CourseWeaveIntegrationService service,
                                ObjectMapper objectMapper,
                                CourseWeaveIntegrationProperties properties) {
            this.service = service;
            this.objectMapper = objectMapper;
            this.properties = properties;
        }

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                throws IOException {
            HttpSession session = request.getSession(false);
            if (session == null) {
                if (properties.isEnabled() && hasCampSessionCookie(request)) {
                    return reject(response, 401, "联通会话已失效，请返回文枢重新登录");
                }
                return true;
            }
            Object marker = session.getAttribute(CourseWeaveSession.ATTRIBUTE);
            if (marker == null) {
                return true;
            }
            if (!(marker instanceof CourseWeaveSession stored)) {
                invalidateQuietly(session);
                return reject(response, 401, "联通身份已失效，请返回文枢重新登录");
            }
            Object studentObj = session.getAttribute("student");
            if (session.getAttribute("teacher") != null
                    || !(studentObj instanceof Student student)
                    || !stored.studentNo().equals(student.getStudentNo())) {
                invalidateQuietly(session);
                return reject(response, 401, "联通身份已失效，请返回文枢重新登录");
            }
            try {
                service.verify(stored);
                return true;
            } catch (IntegrationException ex) {
                if (ex.status() == 503) {
                    return reject(response, 503, ex.getMessage());
                }
                invalidateQuietly(session);
                String message = ex.status() == 401 ? ex.getMessage() : "联通身份已失效，请返回文枢重新登录";
                return reject(response, 401, message);
            } catch (RuntimeException ex) {
                guardLog.error("CourseWeave session guard failed type={}", ex.getClass().getSimpleName());
                return reject(response, 503, "文枢服务暂时不可用，请稍后重试");
            }
        }

        private static boolean hasCampSessionCookie(HttpServletRequest request) {
            jakarta.servlet.http.Cookie[] cookies = request.getCookies();
            if (cookies == null) {
                return false;
            }
            for (jakarta.servlet.http.Cookie cookie : cookies) {
                if ("CAMP_SESSION".equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return true;
                }
            }
            return false;
        }

        private boolean reject(HttpServletResponse response, int status, String message) throws IOException {
            response.setStatus(status);
            response.setContentType("application/json;charset=UTF-8");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", status);
            body.put("message", message);
            body.put("data", null);
            response.getWriter().write(objectMapper.writeValueAsString(body));
            return false;
        }

        private static void invalidateQuietly(HttpSession session) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Another request already ended this session.
            }
        }
    }
}
