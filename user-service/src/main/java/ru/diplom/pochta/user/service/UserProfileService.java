package ru.diplom.pochta.user.service;

import org.springframework.stereotype.Service;
import ru.diplom.pochta.user.dto.UserProfileRequest;
import ru.diplom.pochta.user.dto.UserProfileResponse;
import ru.diplom.pochta.user.entity.UserProfile;
import ru.diplom.pochta.user.repository.UserProfileRepository;

@Service
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;

    public UserProfileService(UserProfileRepository userProfileRepository) {
        this.userProfileRepository = userProfileRepository;
    }

    public UserProfileResponse createOrUpdate(UserProfileRequest request) {
        UserProfile profile = userProfileRepository.findByUsername(request.username()).orElseGet(UserProfile::new);
        profile.setUsername(request.username());
        profile.setFullName(request.fullName());
        profile.setEmail(request.email());
        profile.setDepartment(request.department());
        UserProfile saved = userProfileRepository.save(profile);
        return toResponse(saved);
    }

    public UserProfileResponse findByUsername(String username) {
        UserProfile profile = userProfileRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        return toResponse(profile);
    }

    private UserProfileResponse toResponse(UserProfile profile) {
        return new UserProfileResponse(
                profile.getUsername(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getDepartment()
        );
    }
}
