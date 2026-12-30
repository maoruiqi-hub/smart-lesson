package com.smartcourse.backend.config;

import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.SessionTokens;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class TicketAuthenticationFilterTest {
    private final SessionTokens tokens = new SessionTokens();
    private final UserRepository users = mock(UserRepository.class);
    private final TicketAuthenticationFilter filter = new TicketAuthenticationFilter(tokens, users);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsForgedLegacyHeaderAndMediaCookieOnRestApi() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer user-31");
        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull());
        MockHttpServletRequest cookieOnly = new MockHttpServletRequest("GET", "/api/tasks");
        cookieOnly.setCookies(new Cookie("SC_MEDIA", tokens.issue(31L)));
        filter.doFilter(cookieOnly, new MockHttpServletResponse(),
                (req, res) -> assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull());
        verifyNoInteractions(users);
    }

    @Test
    void serverTicketResolvesCurrentRoleAndCanBeRevoked() throws Exception {
        String ticket = tokens.issue(31L);
        String other = tokens.issue(31L);
        assertThat(other).isNotEqualTo(ticket);
        User teacher = new User();
        teacher.setUserType("TEACHER");
        teacher.setStatus("ENABLED");
        when(users.findByIdAndDeletedFalse(31L)).thenReturn(Optional.of(teacher));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer " + ticket);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            var identity = SecurityContextHolder.getContext().getAuthentication();
            assertThat(identity.getPrincipal()).isEqualTo(31L);
            assertThat(identity.getAuthorities()).extracting("authority").containsExactly("ROLE_TEACHER");
            assertThat(((HttpServletRequest) req).getHeader("Authorization")).isEqualTo("Bearer user-31");
        });
        tokens.revoke(ticket);
        assertThat(tokens.resolve(ticket)).isNull();
        assertThat(tokens.resolve(other)).isEqualTo(31L);
        tokens.revokeAll(31L);
        assertThat(tokens.resolve(other)).isNull();
    }
}
