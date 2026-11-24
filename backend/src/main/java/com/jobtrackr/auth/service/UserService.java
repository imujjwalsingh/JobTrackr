package com.jobtrackr.auth.service;

import com.jobtrackr.auth.repository.UserRepository;
import com.jobtrackr.auth.web.dto.UserResponse;
import com.jobtrackr.common.error.NotFoundException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The auth module's public API for other modules (they never touch UserRepository or the User entity). */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserResponse getProfile(UUID userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }

    public Optional<UserContact> findContact(UUID userId) {
        return userRepository.findById(userId).map(u -> new UserContact(u.getId(), u.getEmail(), u.getName()));
    }

    public record UserContact(UUID id, String email, String name) {
    }
}
