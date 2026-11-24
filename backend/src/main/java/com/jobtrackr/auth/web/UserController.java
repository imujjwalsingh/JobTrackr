package com.jobtrackr.auth.web;

import com.jobtrackr.auth.service.UserService;
import com.jobtrackr.auth.web.dto.UserResponse;
import com.jobtrackr.common.security.CurrentUserId;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public UserResponse me(@CurrentUserId UUID userId) {
        return userService.getProfile(userId);
    }
}
