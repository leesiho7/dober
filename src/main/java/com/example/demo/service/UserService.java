package com.example.demo.service;

import com.example.demo.model.dto.LoginRequest;
import com.example.demo.model.dto.RegisterUserRequest;
import com.example.demo.service.exception.UnauthorizedException;
import com.example.demo.model.dto.UserResponse;
import com.example.demo.model.entity.Trader;
import com.example.demo.repository.TraderRepository;
import com.example.demo.service.exception.DuplicateResourceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class UserService {

    private final TraderRepository traderRepository;
    private final PasswordHasher passwordHasher;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * "View on this device": verifies the signup password and issues a fresh view token. The previous token stops
     * working (single active token). Unknown ids and wrong passwords return the same error.
     */
    @Transactional
    public UserResponse login(LoginRequest request) {
        String normalizedUserId = request.userId().trim().toLowerCase(Locale.ROOT);
        loginAttemptLimiter.assertNotLocked(normalizedUserId);
        Trader trader = traderRepository.findByHandle(normalizedUserId).orElse(null);
        if (trader == null || !passwordHasher.matches(request.password(), trader.getPasswordHash())) {
            loginAttemptLimiter.recordFailure(normalizedUserId);
            throw new UnauthorizedException("아이디 또는 비밀번호가 올바르지 않습니다.");
        }
        loginAttemptLimiter.recordSuccess(normalizedUserId);
        String viewToken = trader.issueViewToken();
        traderRepository.save(trader);
        return UserResponse.created(trader, viewToken);
    }

    @Transactional
    public UserResponse registerUser(RegisterUserRequest request) {
        String normalizedUserId = request.userId().trim().toLowerCase(Locale.ROOT);
        if (traderRepository.findByHandle(normalizedUserId).isPresent()) {
            throw new DuplicateResourceException("User id is already registered: " + normalizedUserId);
        }
        Trader trader = new Trader(normalizedUserId, normalizedUserId, passwordHasher.hash(request.password()));
        String viewToken = trader.issueViewToken();
        trader = traderRepository.save(trader);
        return UserResponse.created(trader, viewToken);
    }
}
