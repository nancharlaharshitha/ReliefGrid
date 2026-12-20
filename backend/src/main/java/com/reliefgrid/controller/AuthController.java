package com.reliefgrid.controller;

import com.reliefgrid.dto.AuthDtos;
import com.reliefgrid.model.AppUser;
import com.reliefgrid.repository.AppUserRepository;
import com.reliefgrid.security.CurrentUserService;
import com.reliefgrid.security.JwtService;
import com.reliefgrid.service.AuditService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authManager;
    private final JwtService jwtService;
    private final CurrentUserService currentUser;
    private final AuditService auditService;

    public AuthController(
        AppUserRepository users,
        PasswordEncoder encoder,
        AuthenticationManager authManager,
        JwtService jwtService,
        CurrentUserService currentUser,
        AuditService auditService
    ) {
        this.users = users;
        this.encoder = encoder;
        this.authManager = authManager;
        this.jwtService = jwtService;
        this.currentUser = currentUser;
        this.auditService = auditService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest d) {
        String email = d.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        AppUser u = new AppUser();
        u.setFullName(d.fullName().trim());
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(d.password()));
        u.setRole(d.role());
        u.setOrganization(d.organization() == null || d.organization().isBlank()
            ? "ReliefGrid Partner" : d.organization().trim());
        AppUser saved = users.save(u);
        log.info("Registered new user email={} role={}", saved.getEmail(), saved.getRole());
        auditService.record("USER_REGISTERED", "User", saved.getId(), "Role=" + saved.getRole());

        String token = jwtService.generateToken(saved);
        return ResponseEntity.status(HttpStatus.CREATED).body(toAuthResponse(saved, token));
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest d) {
        String email = d.email().trim().toLowerCase();
        authManager.authenticate(new UsernamePasswordAuthenticationToken(email, d.password()));
        AppUser u = users.findByEmailIgnoreCase(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        String token = jwtService.generateToken(u);
        log.info("User signed in email={} role={}", u.getEmail(), u.getRole());
        return toAuthResponse(u, token);
    }

    @GetMapping("/me")
    public AuthDtos.UserResponse me() {
        AppUser u = currentUser.require();
        return toUserResponse(u);
    }

    private AuthDtos.AuthResponse toAuthResponse(AppUser u, String token) {
        return new AuthDtos.AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), toUserResponse(u));
    }

    private AuthDtos.UserResponse toUserResponse(AppUser u) {
        return new AuthDtos.UserResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.getOrganization());
    }
}
