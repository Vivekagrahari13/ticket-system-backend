package com.ticket.system.auth;

import com.ticket.system.auth.dto.LoginRequest;
import com.ticket.system.auth.dto.RegisterRequest;
import com.ticket.system.auth.dto.UserResponse;
import com.ticket.system.auth.ratelimit.TokenBucketLimiter;
import com.ticket.system.common.exception.TooManyRequestsException;
import com.ticket.system.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
//@RequiredArgsConstructor
@Validated
@Tag(name = "Auth", description = "Register, log in and out")
public class AuthController {

    private final AuthService authService;
    private final TokenBucketLimiter loginLimiter;

    public AuthController(AuthService authService,
                          @Qualifier("loginLimiter") TokenBucketLimiter loginLimiter) {
        this.authService = authService;
        this.loginLimiter = loginLimiter;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@RequestBody @Valid RegisterRequest registerRequest){
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(registerRequest));
    }

    @Operation(summary = "Log in", description = "Checks credentials and sets the token cookie",
            security = {})   // no cookie needed to call this
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged in"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "401", description = "Invalid email or password")
    })
    @PostMapping("/login")
    public ResponseEntity<UserResponse> login(@RequestBody @Valid LoginRequest loginRequest, HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse){
        var decision = loginLimiter.tryAcquire(httpServletRequest.getRemoteAddr());
        if(!decision.allowed()){
            throw new TooManyRequestsException("Too many login attempts. Please try again later.",
                    decision.retryAfterSeconds());
        }
        return ResponseEntity.ok(authService.login(loginRequest, httpServletResponse));

    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletResponse response) {
        authService.logout(response);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal CustomUserDetails me) {
        return ResponseEntity.ok(new UserResponse(me.getId(), me.getEmail(), me.getRole()));
    }
}
