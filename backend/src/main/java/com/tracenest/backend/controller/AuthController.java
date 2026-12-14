
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.AuthResponse;
import com.tracenest.backend.dto.UserLoginRequest;
import com.tracenest.backend.dto.UserRegistrationRequest;
import com.tracenest.backend.dto.UserRegistrationResponse;
import com.tracenest.backend.service.AuthService;
import com.tracenest.backend.service.UserAccountService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserAccountService userAccountService;
    private final AuthService authService;

    public AuthController(
            UserAccountService userAccountService,
            AuthService authService) {

        this.userAccountService = userAccountService;
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserRegistrationResponse register(
            @Valid @RequestBody UserRegistrationRequest request) {

        return userAccountService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody UserLoginRequest request) {

        return authService.login(request);
    }
}
