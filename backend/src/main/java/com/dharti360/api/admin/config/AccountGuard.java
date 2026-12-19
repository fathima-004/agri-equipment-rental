package com.dharti360.api.admin.config;

import com.dharti360.api.admin.repository.AccountLookup;
import com.dharti360.api.login.view.AccountView;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

/**
 * Runs after Spring Security on every API call with a session: a suspended or removed account loses its session
 * on its very next request, not only at its next sign-in.
 */
@Component
public class AccountGuard extends OncePerRequestFilter {
    private final AccountLookup accounts;

    public AccountGuard(AccountLookup accounts) { this.accounts = accounts; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.equals("/api/login/csrf") || path.equals("/api/login/options")
                || path.equals("/api/login/logout");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AccountView account) {
            var stored = accounts.byAccountId(account.id());
            if (stored.isEmpty() || stored.get().isBanned()) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                response.setStatus(stored.isEmpty() ? 401 : 403);
                response.setContentType("application/json");
                response.getWriter().write(stored.isEmpty() ? "{\"message\":\"This account no longer exists.\"}"
                        : "{\"message\":\"This account has been suspended.\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
