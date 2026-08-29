package com.exelynt.booking.service;

import com.exelynt.booking.dto.auth.LoginRequest;
import com.exelynt.booking.dto.auth.LoginResponse;
import com.exelynt.booking.security.AuthenticatedUser;
import com.exelynt.booking.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public LoginResponse login(LoginRequest request) {
        // Delegates to Spring Security's AuthenticationManager, which uses the
        // configured DaoAuthenticationProvider + BCryptPasswordEncoder to verify
        // the password hash. Throws BadCredentialsException on failure, handled
        // centrally by GlobalExceptionHandler -> 401.
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));

        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        String token = jwtService.generateToken(principal, principal.getUser().getRole().name());

        return LoginResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .build();
    }
}
