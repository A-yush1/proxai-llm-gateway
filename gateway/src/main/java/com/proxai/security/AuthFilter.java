package com.proxai.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.proxai.account.AccessTokens;
import com.proxai.common.RefusedException;
import com.proxai.project.ApiKeyService;
import com.proxai.project.ProjectRepository;
import com.proxai.usage.Journey;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Finds out who is asking, before any controller runs.
 *
 * <pre>
 * /health, /auth/...   everybody
 * /v1/...              an app with an API key, or a person who is logged in and names a project
 * /account/...         a person who is logged in
 * all others           a person who is logged in and names a project
 * </pre>
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private final ApiKeyService apiKeys;
    private final AccessTokens accessTokens;
    private final ProjectRepository projects;
    private final HandlerExceptionResolver errors;

    public AuthFilter(ApiKeyService apiKeys, AccessTokens accessTokens, ProjectRepository projects,
                      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        this.apiKeys = apiKeys;
        this.accessTokens = accessTokens;
        this.projects = projects;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.equals("/health") || path.startsWith("/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var journey = new Journey();
        response.setHeader("X-Request-Id", journey.id().toString());
        request.setAttribute("journey", journey);
        try {
            identify(request, journey);
        } catch (RefusedException | DataAccessException e) {
            errors.resolveException(request, response, null, e);  // ErrorHandler writes the answer
            return;
        }
        chain.doFilter(request, response);
    }

    /** Leaves the result in the request, where the controllers find it. */
    private void identify(HttpServletRequest request, Journey journey) {
        String path = request.getRequestURI();
        String token = bearerToken(request);
        if (path.startsWith("/v1/") && token.startsWith(ApiKeyService.PREFIX)) {
            request.setAttribute("caller", journey.step("API key", () -> apiKeys.find(token)));
            return;
        }
        long userId = accessTokens.check(token);
        request.setAttribute("userId", userId);
        if (!path.startsWith("/account/")) {
            long projectId = projectId(request);
            request.setAttribute("caller", journey.step("Login", () -> findMember(projectId, userId)));
        }
    }

    private String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.toLowerCase().startsWith("bearer ")) {
            throw new RefusedException(HttpStatus.UNAUTHORIZED,
                    "Send your API key or login token as 'Authorization: Bearer <key>'");
        }
        return header.substring("Bearer ".length());
    }

    private long projectId(HttpServletRequest request) {
        try {
            return Long.parseLong(request.getHeader("X-Project-Id"));
        } catch (NumberFormatException e) {
            throw new RefusedException(HttpStatus.BAD_REQUEST, "The header X-Project-Id must be the number of your project");
        }
    }

    private Caller findMember(long projectId, long userId) {
        Role role = projects.findRole(projectId, userId).orElseThrow(
                () -> new RefusedException(HttpStatus.FORBIDDEN, "You are not a member of this project"));
        return new Caller(projectId, role, "user:" + userId, "Dashboard");
    }
}
