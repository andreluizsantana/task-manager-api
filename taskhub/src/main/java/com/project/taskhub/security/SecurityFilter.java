package com.project.taskhub.security;

import com.project.taskhub.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class SecurityFilter extends OncePerRequestFilter {

    private final TokenConfiguration tokenConfiguration;
    private final UserRepository users;

    public SecurityFilter(TokenConfiguration tokenConfiguration, UserRepository users) {
        this.users = users;
        this.tokenConfiguration = tokenConfiguration;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");

        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            var optionUser =
                    tokenConfiguration
                            .validateToken(token)
                            .filter(
                                    u ->
                                            users.existsByIdAndEmailAndInactiveFalse(
                                                    u.userId(), u.email()));

            if (optionUser.isPresent()) {
                var principal = optionUser.get();
                var auth =
                        new UsernamePasswordAuthenticationToken(
                                principal, null, Collections.emptyList());
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }

        filterChain.doFilter(request, response);
    }
}
