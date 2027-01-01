package com.yitinsun.registration.config;

import com.yitinsun.registration.api.ProblemWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UnknownPathFilter extends OncePerRequestFilter {

    private static final List<String> PREFIXES = List.of(
            "/api/public/",
            "/api/auth/me",
            "/api/registrations",
            "/saml2/",
            "/login/saml2/",
            "/logout",
            "/actuator/health");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isLegal(path) || isBrownfield(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        ProblemWriter.write(response, HttpStatus.NOT_FOUND, "Not Found", "Not found");
    }

    static boolean isLegal(String path) {
        if ("/".equals(path) || "/error".equals(path) || "/api/auth/me".equals(path)
                || "/api/public/protocols".equals(path) || "/logout".equals(path)) {
            return true;
        }
        return PREFIXES.stream().anyMatch(path::startsWith);
    }

    static boolean isBrownfield(String path) {
        return path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || "/swagger-ui.html".equals(path);
    }
}
