package com.example.demo.service;

import com.example.demo.model.dto.RegisterUserRequest;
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
