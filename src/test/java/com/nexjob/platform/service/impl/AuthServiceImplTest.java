package com.nexjob.platform.service.impl;

import com.nexjob.platform.dto.request.LoginRequest;
import com.nexjob.platform.dto.request.RegisterRequest;
import com.nexjob.platform.dto.request.ResetPasswordRequest;
import com.nexjob.platform.dto.response.LoginResponse;
import com.nexjob.platform.dto.response.UserResponse;
import com.nexjob.platform.entity.PasswordResetToken;
import com.nexjob.platform.entity.Role;
import com.nexjob.platform.entity.User;
import com.nexjob.platform.enums.RoleName;
import com.nexjob.platform.exception.BusinessException;
import com.nexjob.platform.exception.DuplicateResourceException;
import com.nexjob.platform.mapper.UserMapper;
import com.nexjob.platform.repository.CategoryRepository;
import com.nexjob.platform.repository.PasswordResetTokenRepository;
import com.nexjob.platform.repository.ProviderProfileRepository;
import com.nexjob.platform.repository.RoleRepository;
import com.nexjob.platform.repository.UserRepository;
import com.nexjob.platform.security.JwtTokenProvider;
import com.nexjob.platform.security.RateLimiter;
import com.nexjob.platform.service.EmailService;
import com.nexjob.platform.service.PostalCodeLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ProviderProfileRepository providerProfileRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private PostalCodeLookupService postalCodeLookupService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private UserMapper userMapper;
    @Mock private EmailService emailService;

    private RateLimiter rateLimiter;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        rateLimiter = new RateLimiter();
        authService = new AuthServiceImpl(
                userRepository,
                roleRepository,
                categoryRepository,
                providerProfileRepository,
                passwordResetTokenRepository,
                postalCodeLookupService,
                passwordEncoder,
                authenticationManager,
                jwtTokenProvider,
                userMapper,
                emailService,
                rateLimiter
        );
    }

    @Test
    @DisplayName("Registro de cliente rechaza correos duplicados")
    void register_shouldRejectDuplicateEmail() {
        when(userRepository.existsByEmail("existe@test.com")).thenReturn(true);

        RegisterRequest req = new RegisterRequest();
        req.setEmail("existe@test.com");
        req.setPassword("Password123!");
        req.setFirstName("Ana");
        req.setLastName("Lopez");

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Ya existe una cuenta con ese correo");
    }

    @Test
    @DisplayName("Registro de cliente rechaza cuando la confirmacion de contrasena no coincide")
    void register_shouldRejectMismatchedConfirmPassword() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("nuevo@test.com");
        req.setPassword("Password123!");
        req.setConfirmPassword("OtraPassword999!");
        req.setFirstName("Ana");
        req.setLastName("Lopez");

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Las contrasenas no coinciden");
    }

    @Test
    @DisplayName("Registro de cliente asigna siempre rol CLIENT y devuelve JWT")
    void register_shouldAssignClientRoleAndReturnJwt() {
        Role clientRole = Role.builder().id(1L).name(RoleName.CLIENT).build();
        when(userRepository.existsByEmail("nuevo@test.com")).thenReturn(false);
        when(roleRepository.findByName(RoleName.CLIENT)).thenReturn(Optional.of(clientRole));
        when(passwordEncoder.encode("Password123!")).thenReturn("hashed-pw");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(jwtTokenProvider.generateToken(any(User.class))).thenReturn("jwt-token-123");
        when(userMapper.toResponse(any(User.class))).thenReturn(
                UserResponse.builder().id(99L).email("nuevo@test.com").role("CLIENT").build()
        );

        RegisterRequest req = new RegisterRequest();
        req.setEmail("nuevo@test.com");
        req.setPassword("Password123!");
        req.setFirstName("Ana");
        req.setLastName("Lopez");

        LoginResponse response = authService.register(req);

        assertThat(response.getToken()).isEqualTo("jwt-token-123");
        assertThat(response.getUser().getRole()).isEqualTo("CLIENT");
    }

    @Test
    @DisplayName("Login bloquea fuerza bruta tras exceder el limite de intentos por correo")
    void login_shouldThrottleBruteForceAttempts() {
        LoginRequest req = new LoginRequest();
        req.setEmail("victima@test.com");
        req.setPassword("wrong");

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new RuntimeException("Bad credentials"));

        for (int i = 0; i < 8; i++) {
            assertThatThrownBy(() -> authService.login(req, "127.0.0.1"))
                    .isInstanceOf(RuntimeException.class);
        }

        // El intento #9 debe ser bloqueado por RateLimiter antes de llegar a AuthenticationManager
        assertThatThrownBy(() -> authService.login(req, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Demasiados intentos de inicio de sesion");
    }

    @Test
    @DisplayName("Recuperacion de contrasena incrementa contador de intentos fallidos cuando el codigo es incorrecto")
    void resetPassword_shouldIncrementAttemptsOnInvalidCode() {
        User user = User.builder().id(1L).email("user@test.com").build();
        PasswordResetToken token = PasswordResetToken.builder()
                .id(10L)
                .user(user)
                .token("hash-que-no-coincide")
                .attempts(2)
                .createdAt(LocalDateTime.now().minusMinutes(2))
                .expiresAt(LocalDateTime.now().plusMinutes(28))
                .build();

        when(passwordResetTokenRepository.findByUser_EmailAndUsedAtIsNull("user@test.com"))
                .thenReturn(List.of(token));

        ResetPasswordRequest req = new ResetPasswordRequest();
        req.setEmail("user@test.com");
        req.setCode("ABCDEF");
        req.setNewPassword("NuevaPass123!");

        assertThatThrownBy(() -> authService.resetPassword(req, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Intentos restantes: 2");

        assertThat(token.getAttempts()).isEqualTo(3);
        verify(passwordResetTokenRepository).save(token);
    }
}
