package com.nexjob.platform.controller;

import com.nexjob.platform.dto.ApiResponse;
import com.nexjob.platform.dto.request.ForgotPasswordRequest;
import com.nexjob.platform.dto.request.LoginRequest;
import com.nexjob.platform.dto.request.RegisterProviderRequest;
import com.nexjob.platform.dto.request.RegisterRequest;
import com.nexjob.platform.dto.request.ResetPasswordRequest;
import com.nexjob.platform.dto.request.ValidateResetCodeRequest;
import com.nexjob.platform.dto.response.LoginResponse;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.mapper.UserMapper;
import com.nexjob.platform.security.JwtAuthFilter;
import com.nexjob.platform.service.AuthService;
import com.nexjob.platform.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    public static final String REFRESH_COOKIE_NAME = "nexjob_refresh";

    private final AuthService authService;
    private final UserMapper userMapper;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.jwt.expiration:900000}")
    private long jwtExpirationMs;

    @Value("${app.jwt.refresh-expiration-days:7}")
    private long refreshExpirationDays;

    @Value("${app.jwt.cookie-secure:false}")
    private boolean cookieSecure;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<LoginResponse>> register(@Valid @RequestBody RegisterRequest request,
                                                               HttpServletRequest httpRequest) {
        LoginResponse response = authService.register(request);
        User user = authService.findUserByEmail(response.getUser().getEmail());
        var issued = refreshTokenService.issueForUser(user, httpRequest.getHeader("User-Agent"), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, buildAuthCookie(response.getToken()).toString())
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(issued.rawToken()).toString())
                .body(ApiResponse.ok(response, "Cuenta creada correctamente"));
    }

    @PostMapping("/register-provider")
    public ResponseEntity<ApiResponse<LoginResponse>> registerProvider(@Valid @RequestBody RegisterProviderRequest request,
                                                                       HttpServletRequest httpRequest) {
        LoginResponse response = authService.registerProvider(request);
        User user = authService.findUserByEmail(response.getUser().getEmail());
        var issued = refreshTokenService.issueForUser(user, httpRequest.getHeader("User-Agent"), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.SET_COOKIE, buildAuthCookie(response.getToken()).toString())
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(issued.rawToken()).toString())
                .body(ApiResponse.ok(response, "Cuenta de prestador creada correctamente"));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        LoginResponse response = authService.login(request, httpRequest.getRemoteAddr());
        User user = authService.findUserByEmail(response.getUser().getEmail());
        var issued = refreshTokenService.issueForUser(user, httpRequest.getHeader("User-Agent"), httpRequest.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildAuthCookie(response.getToken()).toString())
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(issued.rawToken()).toString())
                .body(ApiResponse.ok(response));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<LoginResponse>> refresh(HttpServletRequest httpRequest) {
        String refreshCookie = extractRefreshCookie(httpRequest);
        if (refreshCookie != null) {
            var rotated = refreshTokenService.rotate(
                    refreshCookie, httpRequest.getHeader("User-Agent"), httpRequest.getRemoteAddr());
            LoginResponse response = authService.issueTokenForUser(rotated.user());
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, buildAuthCookie(response.getToken()).toString())
                    .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(rotated.rawToken()).toString())
                    .body(ApiResponse.ok(response, "Sesion renovada"));
        }

        // Fallback para clientes Bearer sin cookie de refresh (mientras el JWT siga vigente/gracia)
        LoginResponse response = authService.refresh();
        User user = authService.getCurrentUser();
        var issued = refreshTokenService.issueForUser(user, httpRequest.getHeader("User-Agent"), httpRequest.getRemoteAddr());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildAuthCookie(response.getToken()).toString())
                .header(HttpHeaders.SET_COOKIE, buildRefreshCookie(issued.rawToken()).toString())
                .body(ApiResponse.ok(response, "Sesion renovada"));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest httpRequest) {
        refreshTokenService.revokeByRawToken(extractRefreshCookie(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, buildClearAuthCookie().toString())
                .header(HttpHeaders.SET_COOKIE, buildClearRefreshCookie().toString())
                .body(ApiResponse.ok(null, "Sesion cerrada correctamente"));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<?>> me() {
        return ResponseEntity.ok(ApiResponse.ok(userMapper.toResponse(authService.getCurrentUser())));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
        authService.forgotPassword(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok(null, "Si el correo esta registrado, te enviamos un codigo para restablecer tu contrasena"));
    }

    @PostMapping("/validate-reset-code")
    public ResponseEntity<ApiResponse<Void>> validateResetCode(@Valid @RequestBody ValidateResetCodeRequest request, HttpServletRequest httpRequest) {
        authService.validateResetCode(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok(null, "Codigo valido"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest httpRequest) {
        authService.resetPassword(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok(null, "Tu contrasena fue actualizada correctamente"));
    }

    private ResponseCookie buildAuthCookie(String token) {
        long maxAgeSeconds = Math.max(60L, (jwtExpirationMs / 1000L) + 900L);
        return ResponseCookie.from(JwtAuthFilter.JWT_COOKIE_NAME, token != null ? token : "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofSeconds(maxAgeSeconds))
                .build();
    }

    private ResponseCookie buildClearAuthCookie() {
        return ResponseCookie.from(JwtAuthFilter.JWT_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }

    private ResponseCookie buildRefreshCookie(String rawToken) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, rawToken != null ? rawToken : "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(Duration.ofDays(Math.max(1L, refreshExpirationDays)))
                .build();
    }

    private ResponseCookie buildClearRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(Duration.ZERO)
                .build();
    }

    private static String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) {
            if (REFRESH_COOKIE_NAME.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return c.getValue().trim();
            }
        }
        return null;
    }
}
