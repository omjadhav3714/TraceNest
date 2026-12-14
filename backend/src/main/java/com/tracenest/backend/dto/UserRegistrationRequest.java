
package com.tracenest.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserRegistrationRequest(

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Size(min = 8, max = 72)
        @jakarta.validation.constraints.Pattern(
                regexp = "^[\\s\\S]*$",
                message = "Invalid password"
        )
        String password

) {

    @jakarta.validation.constraints.AssertTrue(
            message = "Password must not exceed 72 UTF-8 bytes"
    )
    public boolean isPasswordWithinBcryptLimit() {
        return password == null
                || password.getBytes(
                        java.nio.charset.StandardCharsets.UTF_8
                ).length <= 72;
    }
}
