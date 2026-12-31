package com.proxai.account;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.account.AccountService.Tokens;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The only endpoints that work without a login, because they create one. */
@RestController
@RequestMapping("/auth")
public class AuthController {

    public record NewUser(@NotNull(message = "email is required")
                          @Email(regexp = ".+@.+", message = "This is not an email address") String email,
                          @NotNull(message = "password is required")
                          @Pattern(regexp = ".{8,}", message = "The password needs at least 8 characters") String password) {
    }

    public record Credentials(@NotBlank(message = "email is required") String email,
                              @NotBlank(message = "password is required") String password) {
    }

    public record RefreshToken(@NotBlank(message = "refresh_token is required")
                               @JsonProperty("refresh_token") String refreshToken) {
    }

    private final AccountService accounts;

    public AuthController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/register")
    public Tokens register(@Valid @RequestBody NewUser user) {
        return accounts.register(user.email(), user.password());
    }

    @PostMapping("/login")
    public Tokens login(@Valid @RequestBody Credentials user) {
        return accounts.login(user.email(), user.password());
    }

    @PostMapping("/refresh")
    public Tokens refresh(@Valid @RequestBody RefreshToken token) {
        return accounts.refresh(token.refreshToken());
    }

    @PostMapping("/logout")
    public void logout(@Valid @RequestBody RefreshToken token) {
        accounts.logout(token.refreshToken());
    }
}
