package com.strayhelp.backend.dto;

import com.strayhelp.backend.model.Role;
import com.strayhelp.backend.model.User;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

// What the API returns about a user.
// passwordHash is intentionally ABSENT: a field that isn't in the DTO can
// never leak into JSON, no matter what the entity contains.
@Getter
@Setter
public class UserResponse {

    private UUID id;
    private String name;
    private String email;
    private String phone;
    private Role role;
    private Instant createdAt;

    // Entity -> DTO mapping in one place, shared by UserService (register)
    // and AuthService (login) so the two can't drift apart.
    public static UserResponse from(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setName(user.getName());
        response.setEmail(user.getEmail());
        response.setPhone(user.getPhone());
        response.setRole(user.getRole());
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }
}
