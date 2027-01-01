package com.example.loginsystem.service;

import com.example.loginsystem.api.AppException;
import com.example.loginsystem.api.ErrorCode;
import com.example.loginsystem.config.AppProperties;
import com.example.loginsystem.domain.UserAccount;
import com.example.loginsystem.repository.UserAccountRepository;
import com.example.loginsystem.security.JwtService;
import com.example.loginsystem.state.SecurityStateStore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

@Service
public class TokenSessionService {
    private static final String REFRESH_PREFIX = "refresh:";
    private static final String OWNER_PREFIX = "refresh-owner:";

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final SecurityStateStore stateStore;
    private final UserAccountRepository userRepository;
    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();

    public TokenSessionService(JwtService jwtService, ObjectMapper objectMapper,
                               SecurityStateStore stateStore, UserAccountRepository userRepository,
                               AppProperties properties) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.stateStore = stateStore;
        this.userRepository = userRepository;
        this.properties = properties;
    }

    public JwtService.IssuedToken issueAccess(String username) {
        return jwtService.issue(username);
    }

    public String issueRefresh(String username) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String owner = serialize(new RefreshOwner(username, Instant.now()));
        Duration ttl = Duration.ofSeconds(properties.rememberMeTtl());
        stateStore.put(REFRESH_PREFIX + token, owner, ttl);
        stateStore.addToSet(ownerKey(username), token);
        stateStore.expire(ownerKey(username), ttl);
        return token;
    }

    public RotatedSession rotate(String oldToken) {
        if (oldToken == null || !oldToken.matches("^[A-Za-z0-9_-]{43}$")) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        String stored = stateStore.consume(REFRESH_PREFIX + oldToken);
        if (stored == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        RefreshOwner owner = deserialize(stored);
        UserAccount user = userRepository.findByUsername(owner.username())
                .filter(UserAccount::isEnabled)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        stateStore.removeFromSet(ownerKey(owner.username()), oldToken);
        JwtService.IssuedToken access = jwtService.issue(user.getUsername());
        String refresh = issueRefresh(user.getUsername());
        return new RotatedSession(user, access, refresh);
    }

    public void revoke(String token) {
        if (token == null || token.length() > 256) {
            return;
        }
        String stored = stateStore.get(REFRESH_PREFIX + token).orElse(null);
        stateStore.delete(REFRESH_PREFIX + token);
        if (stored != null) {
            try {
                stateStore.removeFromSet(ownerKey(deserialize(stored).username()), token);
            } catch (AppException ignored) {
                // The cookie is still deleted and logout remains idempotent.
            }
        }
    }

    public void revokeAll(String username) {
        Set<String> tokens = stateStore.members(ownerKey(username));
        tokens.forEach(token -> stateStore.delete(REFRESH_PREFIX + token));
        stateStore.delete(ownerKey(username));
    }

    private String serialize(RefreshOwner owner) {
        try {
            return objectMapper.writeValueAsString(owner);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize refresh token owner", exception);
        }
    }

    private RefreshOwner deserialize(String value) {
        try {
            RefreshOwner owner = objectMapper.readValue(value, RefreshOwner.class);
            if (owner.username() == null || owner.createdAt() == null) {
                throw new AppException(ErrorCode.UNAUTHORIZED);
            }
            return owner;
        } catch (JsonProcessingException exception) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
    }

    private static String ownerKey(String username) {
        return OWNER_PREFIX + username;
    }

    private record RefreshOwner(String username, Instant createdAt) {}
    public record RotatedSession(UserAccount user, JwtService.IssuedToken access, String refreshToken) {}
}
