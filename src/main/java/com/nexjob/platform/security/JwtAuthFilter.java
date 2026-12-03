package com.nexjob.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Autentica cada request a partir del JWT enviado en {@code Authorization: Bearer <token>}
 * o en la cookie {@code HttpOnly} {@link #JWT_COOKIE_NAME}. Si el token falta, es invalido
 * o pertenece a una cuenta inactiva, deja pasar el request sin autenticar (las reglas de
 * autorizacion en {@code SecurityConfig} lo rechazan mas adelante si el endpoint lo requiere).
 */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    /**
     * Se marca en el request cuando el JWT si autentico al usuario, para que el
     * AuthenticationEntryPoint de SecurityConfig pueda distinguir "no hay sesion" (401) de
     * "hay sesion pero el rol no alcanza" (403).
     */
    public static final String AUTHENTICATED_ATTRIBUTE = "nexjob.jwtAuthenticated";

    /** Nombre de la cookie HttpOnly donde se almacena el JWT en navegadores. */
    public static final String JWT_COOKIE_NAME = "nexjob_jwt";

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {

        String token = extractToken(request);
        if (token != null) {
            boolean isRefreshEndpoint = "POST".equalsIgnoreCase(request.getMethod())
                    && "/api/auth/refresh".equals(request.getRequestURI());

            boolean valid = isRefreshEndpoint
                    ? jwtTokenProvider.validateTokenForRefresh(token)
                    : jwtTokenProvider.validateToken(token);

            if (valid) {
                String email = isRefreshEndpoint
                        ? jwtTokenProvider.getEmailFromTokenForRefresh(token)
                        : jwtTokenProvider.getEmailFromToken(token);
                try {
                    UserDetails userDetails = userDetailsService.loadUserByUsername(email);
                    if (userDetails.isEnabled() && userDetails.isAccountNonLocked()) {
                        UsernamePasswordAuthenticationToken auth =
                                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                        request.setAttribute(AUTHENTICATED_ATTRIBUTE, Boolean.TRUE);
                    }
                } catch (UsernameNotFoundException ignored) {
                    // Usuario eliminado: continuar sin autenticar.
                }
            }
        }

        chain.doFilter(request, response);
    }

    public String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String bearer = header.substring(7).trim();
            if (!bearer.isEmpty()) {
                return bearer;
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (JWT_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue().trim();
                }
            }
        }
        // Fallback exclusivamente para el stream SSE cuando el navegador no envia headers personalizados en EventSource
        if ("/api/notifications/stream".equals(request.getRequestURI())) {
            String queryToken = request.getParameter("token");
            if (queryToken != null && !queryToken.isBlank()) {
                return queryToken.trim();
            }
        }
        return null;
    }
}
