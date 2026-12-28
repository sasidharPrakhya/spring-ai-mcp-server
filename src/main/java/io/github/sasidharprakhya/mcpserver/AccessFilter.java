package io.github.sasidharprakhya.mcpserver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * An MCP endpoint is open to everyone by default. This filter asks for a token, and rejects
 * browser pages from other sites, which could otherwise reach a server on localhost.
 */
@Component
class AccessFilter extends OncePerRequestFilter {

    private static final int MIN_TOKEN_LENGTH = 16;

    private final byte[] expected;

    private final Set<String> allowedOrigins;

    AccessFilter(@Value("${catalogue.token}") String token,
            @Value("${catalogue.allowed-origins}") Set<String> allowedOrigins) {
        if (token.length() < MIN_TOKEN_LENGTH) {
            throw new IllegalStateException(
                    "Set CATALOGUE_TOKEN to a random value of at least " + MIN_TOKEN_LENGTH + " characters");
        }
        this.expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String origin = request.getHeader("Origin");
        if (origin != null && !this.allowedOrigins.contains(origin)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        String given = request.getHeader("Authorization");
        // isEqual takes the same time wherever the values differ
        if (given == null || !MessageDigest.isEqual(this.expected, given.getBytes(StandardCharsets.UTF_8))) {
            response.setHeader("WWW-Authenticate", "Bearer");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }
}
