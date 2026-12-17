package com.strayhelp.backend.dto;

import lombok.Getter;
import lombok.Setter;

// Returned by a successful login. The client stores "token" and sends it on
// later requests as the header:  Authorization: Bearer <token>
@Getter
@Setter
public class LoginResponse {

    private String token;
    private String tokenType;     // always "Bearer" - tells the client how to send it
    private long expiresIn;       // seconds until the token expires
    private UserResponse user;    // saves the frontend a second "who am I" call
}
