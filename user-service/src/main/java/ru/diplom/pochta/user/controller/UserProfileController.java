package ru.diplom.pochta.user.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.diplom.pochta.user.dto.UserProfileRequest;
import ru.diplom.pochta.user.dto.UserProfileResponse;
import ru.diplom.pochta.user.service.UserProfileService;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @PostMapping
    public ResponseEntity<UserProfileResponse> save(@RequestBody @Valid UserProfileRequest request) {
        return ResponseEntity.ok(userProfileService.createOrUpdate(request));
    }

    @GetMapping("/{username}")
    public ResponseEntity<UserProfileResponse> get(@PathVariable("username") String username) {
        return ResponseEntity.ok(userProfileService.findByUsername(username));
    }
}
