package com.richmax.dovenet.controller;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.richmax.dovenet.dto.GoogleLoginRequest;
import com.richmax.dovenet.dto.LoginRequest;
import com.richmax.dovenet.exception.UserNotFoundException;
import com.richmax.dovenet.repository.UserRepository;
import com.richmax.dovenet.repository.data.User;
import com.richmax.dovenet.security.JwtUtil;
import com.richmax.dovenet.service.GoogleAuthService;
import com.richmax.dovenet.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final GoogleAuthService googleAuthService;

    public AuthController(UserService userService, PasswordEncoder passwordEncoder, JwtUtil jwtUtil, UserRepository userRepository, GoogleAuthService googleAuthService) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.googleAuthService = googleAuthService;
    }

    @PostMapping("/login")
    public Map<String, String> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        // Find user by email now
        User user = userService.findByEmail(request.getEmail());
        if (user == null || user.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new UserNotFoundException("Invalid email or password");
        }

        // Track login
        user.setLastLoginDate(LocalDateTime.now());
        user.setLastLoginIp(httpRequest.getRemoteAddr());
        user.setLastLoginUserAgent(httpRequest.getHeader("User-Agent"));
        userRepository.save(user);

        // Generate token with email as the subject
        String token = jwtUtil.generateToken(user.getEmail());
        return Map.of("token", token);
    }

    @PostMapping("/google")
    public Map<String, String> googleLogin(@RequestBody GoogleLoginRequest request, HttpServletRequest httpRequest) {
        GoogleIdToken.Payload payload = googleAuthService.verifyToken(request.getToken());

        String email = payload.getEmail();
        String googleId = payload.getSubject();
        String firstName = (String) payload.get("given_name");
        String lastName = (String) payload.get("family_name");
        String pictureUrl = (String) payload.get("picture");

        User user = userService.loginOrRegisterWithGoogle(email, googleId, firstName, lastName, pictureUrl);

        // Track login
        user.setLastLoginDate(LocalDateTime.now());
        user.setLastLoginIp(httpRequest.getRemoteAddr());
        user.setLastLoginUserAgent(httpRequest.getHeader("User-Agent"));
        userRepository.save(user);

        // Generate our own JWT
        String token = jwtUtil.generateToken(user.getEmail());
        return Map.of("token", token);
    }
}
