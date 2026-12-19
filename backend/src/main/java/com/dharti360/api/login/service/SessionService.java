package com.dharti360.api.login.service;

import com.dharti360.api.login.view.AccountView;
import jakarta.servlet.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class SessionService {
    public static final String GOOGLE_PROFILE = "pendingGoogleProfile";
    public static final String ADMIN_PORTAL = "googleAdminPortal";
    /** "login" or "signup": a brand-new Google account may only continue from the sign-up buttons. */
    public static final String GOOGLE_INTENT = "googleIntent";
    private final SecurityContextRepository contexts;

    public SessionService(SecurityContextRepository contexts) { this.contexts = contexts; }

    public void signIn(AccountView account, HttpServletRequest request, HttpServletResponse response) {
        request.getSession(true);
        request.changeSessionId();
        request.getSession().removeAttribute(GOOGLE_PROFILE);
        request.getSession().removeAttribute(ADMIN_PORTAL);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                account, null, List.of(new SimpleGrantedAuthority("ROLE_" + account.role()))));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }
}
