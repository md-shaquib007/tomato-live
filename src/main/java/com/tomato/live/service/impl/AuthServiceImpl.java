package com.tomato.live.service.impl;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.dao.CustomerDao;
import com.tomato.live.dao.PasswordResetTokenDao;
import com.tomato.live.dao.RestaurantDao;
import com.tomato.live.dao.RiderDao;
import com.tomato.live.dao.UserDao;
import com.tomato.live.dto.AuthDtos.AuthResponse;
import com.tomato.live.dto.AuthDtos.ChangePasswordRequest;
import com.tomato.live.dto.AuthDtos.ForgotPasswordRequest;
import com.tomato.live.dto.AuthDtos.LoginRequest;
import com.tomato.live.dto.AuthDtos.MessageResponse;
import com.tomato.live.dto.AuthDtos.RegisterRequest;
import com.tomato.live.dto.AuthDtos.ResetPasswordRequest;
import com.tomato.live.entity.CustomerEntity;
import com.tomato.live.entity.PasswordResetTokenEntity;
import com.tomato.live.entity.RestaurantEntity;
import com.tomato.live.entity.RiderEntity;
import com.tomato.live.entity.Role;
import com.tomato.live.entity.UserEntity;
import com.tomato.live.exception.BadRequestException;
import com.tomato.live.exception.ConflictException;
import com.tomato.live.exception.ForbiddenException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.exception.TomatoException;
import com.tomato.live.exception.UnauthorizedException;
import com.tomato.live.security.AuthenticatedUser;
import com.tomato.live.security.JwtService;
import com.tomato.live.security.PasswordPolicyValidator;
import com.tomato.live.service.AuthService;
import com.tomato.live.service.PasswordResetNotifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserDao userDao;
    private final CustomerDao customerDao;
    private final RestaurantDao restaurantDao;
    private final RiderDao riderDao;
    private final PasswordResetTokenDao passwordResetTokenDao;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final PasswordResetNotifier passwordResetNotifier;
    private final JwtService jwtService;
    private final TomatoProperties properties;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userDao.existsByEmail(email)) {
            throw new ConflictException("EMAIL_EXISTS", "Email is already registered");
        }

        Role requestedRole = request.role() != null ? request.role() : Role.CUSTOMER;
        if (requestedRole == Role.ADMIN) {
            throw new ForbiddenException("ADMIN role cannot be self-assigned during public registration");
        }

        passwordPolicyValidator.validate(request.password());

        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(requestedRole);
        user.setPasswordChangedAt(Instant.now());
        user = userDao.save(user);

        UUID actorId = createActorProfile(user, request);
        boolean verified = (requestedRole == Role.CUSTOMER);
        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole(), actorId, user.getTokenVersion());
        return new AuthResponse(user.getId(), actorId, user.getEmail(), user.getRole(), verified, token);
    }

    @Override
    @Transactional(noRollbackFor = {UnauthorizedException.class, TomatoException.class})
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        UserEntity user = userDao.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password"));

        Instant now = Instant.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw new TomatoException(HttpStatus.LOCKED, "ACCOUNT_LOCKED",
                    "Account is temporarily locked due to repeated failed login attempts. Try again later.");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= properties.getSecurity().getMaxFailedLogins()) {
                user.setLockedUntil(now.plus(properties.getSecurity().getLockoutMinutes(), ChronoUnit.MINUTES));
                log.warn("Account locked due to failed login attempts: userId={}", user.getId());
            }
            userDao.save(user);
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password");
        }

        if (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null) {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            userDao.save(user);
        }

        UUID actorId = resolveActorId(user);
        boolean verified = isActorVerified(user);
        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole(), actorId, user.getTokenVersion());
        return new AuthResponse(user.getId(), actorId, user.getEmail(), user.getRole(), verified, token);
    }

    @Override
    @Transactional
    public AuthResponse changePassword(AuthenticatedUser caller, ChangePasswordRequest request) {
        UserEntity user = userDao.findById(caller.userId())
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("INVALID_CURRENT_PASSWORD", "Current password is incorrect");
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new BadRequestException("PASSWORD_UNCHANGED", "New password must be different from current password");
        }
        passwordPolicyValidator.validate(request.newPassword());

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        user.setTokenVersion(user.getTokenVersion() + 1);
        user = userDao.save(user);

        UUID actorId = resolveActorId(user);
        boolean verified = isActorVerified(user);
        String newToken = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole(), actorId, user.getTokenVersion());
        log.info("Password changed and prior tokens revoked: userId={}", user.getId());
        return new AuthResponse(user.getId(), actorId, user.getEmail(), user.getRole(), verified, newToken);
    }

    @Override
    @Transactional
    public MessageResponse forgotPassword(ForgotPasswordRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<UserEntity> userOpt = userDao.findByEmail(email);

        if (userOpt.isPresent()) {
            UserEntity user = userOpt.get();
            Instant now = Instant.now();
            passwordResetTokenDao.invalidateActiveTokensForUser(user.getId(), now);

            String rawToken = generateSecureToken();
            PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
            entity.setUserId(user.getId());
            entity.setTokenHash(sha256Hex(rawToken));
            entity.setExpiresAt(now.plus(properties.getSecurity().getResetTokenMinutes(), ChronoUnit.MINUTES));
            passwordResetTokenDao.save(entity);

            passwordResetNotifier.sendResetToken(user.getEmail(), rawToken);
        }

        // Always return generic response to prevent email enumeration
        return new MessageResponse("If an account with that email exists, password reset instructions have been sent.");
    }

    @Override
    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        passwordPolicyValidator.validate(request.newPassword());

        String tokenHash = sha256Hex(request.token().trim());
        PasswordResetTokenEntity resetToken = passwordResetTokenDao.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("INVALID_RESET_TOKEN", "Invalid or expired password reset token"));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || !resetToken.getExpiresAt().isAfter(now)) {
            throw new BadRequestException("INVALID_RESET_TOKEN", "Invalid or expired password reset token");
        }

        UserEntity user = userDao.findById(resetToken.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(now);
        user.setTokenVersion(user.getTokenVersion() + 1);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userDao.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenDao.save(resetToken);

        log.info("Password reset completed and prior tokens revoked: userId={}", user.getId());
        return new MessageResponse("Password has been reset successfully.");
    }

    @Override
    @Transactional
    public MessageResponse logoutAll(AuthenticatedUser caller) {
        UserEntity user = userDao.findById(caller.userId())
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userDao.save(user);
        log.info("Revoked all active JWT sessions: userId={}", user.getId());
        return new MessageResponse("All active sessions have been revoked.");
    }

    private UUID createActorProfile(UserEntity user, RegisterRequest request) {
        return switch (user.getRole()) {
            case CUSTOMER -> {
                CustomerEntity c = new CustomerEntity();
                c.setUserId(user.getId());
                c.setName(request.name());
                c.setDeliveryLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                c.setDeliveryLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                yield customerDao.save(c).getId();
            }
            case RESTAURANT -> {
                RestaurantEntity r = new RestaurantEntity();
                r.setUserId(user.getId());
                r.setName(request.name());
                r.setLatitude(request.latitude() != null ? request.latitude() : 12.9716);
                r.setLongitude(request.longitude() != null ? request.longitude() : 77.5946);
                r.setActive(false);
                yield restaurantDao.save(r).getId();
            }
            case RIDER -> {
                RiderEntity rider = new RiderEntity();
                rider.setUserId(user.getId());
                rider.setName(request.name());
                rider.setCapacity(request.capacity() != null ? request.capacity() : 2);
                rider.setActive(false);
                rider.setOnline(false);
                rider.setCurrentLoad(0);
                yield riderDao.save(rider).getId();
            }
            case ADMIN -> user.getId();
        };
    }

    private boolean isActorVerified(UserEntity user) {
        return switch (user.getRole()) {
            case CUSTOMER, ADMIN -> true;
            case RESTAURANT -> restaurantDao.findByUserId(user.getId()).map(RestaurantEntity::isActive).orElse(false);
            case RIDER -> riderDao.findByUserId(user.getId()).map(RiderEntity::isActive).orElse(false);
        };
    }

    private UUID resolveActorId(UserEntity user) {
        return switch (user.getRole()) {
            case CUSTOMER -> customerDao.findByUserId(user.getId()).map(CustomerEntity::getId).orElse(null);
            case RESTAURANT -> restaurantDao.findByUserId(user.getId()).map(RestaurantEntity::getId).orElse(null);
            case RIDER -> riderDao.findByUserId(user.getId()).map(RiderEntity::getId).orElse(null);
            case ADMIN -> user.getId();
        };
    }

    private static String generateSecureToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
