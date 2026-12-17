package com.strayhelp.backend.dto;

import com.strayhelp.backend.model.User;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

// The public view of the user who reported a pet: just enough to show
// "reported by Asha". Email, phone, role and passwordHash are deliberately
// absent, so they can never leak through a pet listing.
@Getter
@Setter
public class ReporterResponse {

    private UUID id;
    private String name;

    // Must be called inside a transaction: user.getName() on a LAZY proxy
    // triggers a database load (see PetService).
    public static ReporterResponse from(User user) {
        ReporterResponse response = new ReporterResponse();
        response.setId(user.getId());
        response.setName(user.getName());
        return response;
    }
}
