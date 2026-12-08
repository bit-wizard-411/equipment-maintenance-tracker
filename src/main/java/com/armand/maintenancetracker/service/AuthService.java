package com.armand.maintenancetracker.service;

import com.armand.maintenancetracker.dto.AuthResponse;
import com.armand.maintenancetracker.dto.LoginRequest;
import com.armand.maintenancetracker.dto.RegisterRequest;
import com.armand.maintenancetracker.dto.UserResponse;
import com.armand.maintenancetracker.entity.AppUser;
import com.armand.maintenancetracker.enums.Role;
import com.armand.maintenancetracker.exception.DuplicateResourceException;
import com.armand.maintenancetracker.exception.ResourceNotFoundException;
import com.armand.maintenancetracker.repository.AppUserRepository;
import com.armand.maintenancetracker.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager,
                       AppUserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        UserDetails principal = (UserDetails) authentication.getPrincipal();
        String token = jwtService.generateToken(principal);
        String role = principal.getAuthorities().stream()
                .findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElse("ROLE_TECHNICIAN")
                .replace("ROLE_", "");

        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(),
                principal.getUsername(), role);
    }

    /**
     * Self-registration always creates a TECHNICIAN account. Administrators are provisioned
     * by the seeder or directly in the database.
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new DuplicateResourceException(
                    "Username '" + request.username() + "' is already taken");
        }
        AppUser user = new AppUser();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(Role.TECHNICIAN);
        user.setEnabled(true);
        return toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String username) {
        AppUser user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User", username));
        return toResponse(user);
    }

    private UserResponse toResponse(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.isEnabled(),
                user.getCreatedAt()
        );
    }
}
