
package com.tracenest.backend.service;

import com.tracenest.backend.dto.UserRegistrationRequest;
import com.tracenest.backend.dto.UserRegistrationResponse;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.repository.UserAccountRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserAccountService {

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserAccountService(
            UserAccountRepository repository,
            PasswordEncoder passwordEncoder) {

        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserRegistrationResponse register(
            UserRegistrationRequest request) {

        String email = request.email().trim().toLowerCase();

        if (repository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An account with this email already exists"
            );
        }

        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setPasswordHash(
                passwordEncoder.encode(request.password())
        );
        user.setRole("USER");

        try {
            // Flush immediately so database uniqueness violations
            // are caught inside this method.
            UserAccount saved = repository.saveAndFlush(user);

            return new UserRegistrationResponse(
                    saved.getId(),
                    saved.getEmail(),
                    saved.getRole(),
                    saved.getCreatedAt()
            );

        } catch (DataIntegrityViolationException exception) {

            // Handles simultaneous registration attempts.
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An account with this email already exists"
            );
        }
    }
}
