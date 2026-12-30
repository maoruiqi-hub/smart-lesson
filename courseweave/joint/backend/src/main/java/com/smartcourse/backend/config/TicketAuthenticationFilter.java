package com.smartcourse.backend.config;

import com.smartcourse.backend.entity.User;
import com.smartcourse.backend.repository.UserRepository;
import com.smartcourse.backend.service.SessionTokens;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Only a verified server ticket may become the internal header used by legacy controllers. */
final class TicketAuthenticationFilter extends OncePerRequestFilter {
    private final SessionTokens tokens;
    private final UserRepository users;

    TicketAuthenticationFilter(SessionTokens tokens, UserRepository users) {
        this.tokens = tokens;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        if (java.util.Set.of("/api/kb/login","/api/kb/register","/api/kb/me",
                "/api/kb/users/me","/api/kb/logout").contains(path)) {
            // The optional Kingbase adapter has its own separate accounts.
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        // Only media and the room handshake need cookie authentication. All REST calls require a bearer.
        if (header == null && (path.startsWith("/uploads/") || path.equals("/ws/qa")) && request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("SC_MEDIA".equals(cookie.getName())) token = cookie.getValue();
            }
        }
        Long id = tokens.resolve(token);
        User user = id == null ? null : users.findByIdAndDeletedFalse(id)
                .filter(u -> "ENABLED".equals(u.getStatus()))
                .filter(u -> "TEACHER".equals(u.getUserType()) || "STUDENT".equals(u.getUserType()))
                .orElse(null);
        if (user == null) {
            if (id != null) tokens.revoke(token);
            chain.doFilter(request, response);
            return;
        }

        var principal = UsernamePasswordAuthenticationToken.authenticated(id, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getUserType())));
        principal.setDetails(tokens.aiSession(token));
        SecurityContextHolder.getContext().setAuthentication(principal);
        request.setAttribute(SessionTokens.class.getName(), token);
        if (path.startsWith("/api/") && !path.startsWith("/api/auth/") && !hasMediaCookie(request, token)) {
            // A remembered bearer can restore the browser-only media cookie after a new session.
            response.addHeader("Set-Cookie", org.springframework.http.ResponseCookie.from("SC_MEDIA", token)
                    .path("/").httpOnly(true).secure(request.isSecure()).sameSite("Lax").build().toString());
        }
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override public String getHeader(String name) {
                return "Authorization".equalsIgnoreCase(name) ? "Bearer user-" + id : super.getHeader(name);
            }
            @Override public Enumeration<String> getHeaders(String name) {
                return "Authorization".equalsIgnoreCase(name)
                        ? Collections.enumeration(List.of(getHeader(name))) : super.getHeaders(name);
            }
        }, response);
    }

    private static boolean hasMediaCookie(HttpServletRequest request, String token) {
        if (request.getCookies() == null) return false;
        for (Cookie cookie : request.getCookies()) {
            if ("SC_MEDIA".equals(cookie.getName()) && token.equals(cookie.getValue())) return true;
        }
        return false;
    }
}
