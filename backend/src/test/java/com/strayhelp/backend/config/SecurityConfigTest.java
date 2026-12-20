package com.strayhelp.backend.config;

import com.strayhelp.backend.controller.PetController;
import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.service.PetService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// @WebMvcTest starts only the web layer for PetController (no database,
// no JPA) - much faster than @SpringBootTest. Our security beans aren't part
// of that slice automatically, so @Import pulls them in; the real filter
// chain then runs in front of the controller on every MockMvc request.
@WebMvcTest(PetController.class)
@Import({SecurityConfig.class, JwtConfig.class})
class SecurityConfigTest {

    private static final String VALID_PET = """
            {"species":"Dog","gender":"MALE","size":"MEDIUM",
             "description":"Friendly","location":"Pune","contactPhone":"+919876543210"}
            """;

    // jwt() defaults the "sub" claim to "user"; our controllers parse sub as
    // the user's UUID, so tests set a real UUID like a genuine token would have.
    private static final String USER_ID = UUID.randomUUID().toString();

    @Autowired
    private MockMvc mockMvc;

    // @MockitoBean replaces the real PetService bean with a Mockito mock,
    // so these tests check security only, not pet logic.
    @MockitoBean
    private PetService petService;

    @Test
    void getPets_withoutToken_isPublic() throws Exception {
        when(petService.search(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<PetResponse>(List.of(), 0, 10, 0, 0));

        mockMvc.perform(get("/api/pets"))
                .andExpect(status().isOk());
    }

    @Test
    void postPet_withoutToken_is401WithJsonError() throws Exception {
        mockMvc.perform(post("/api/pets").contentType(MediaType.APPLICATION_JSON).content(VALID_PET))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("{\"error\":\"Authentication required\"}"));
    }

    @Test
    void postPet_withInvalidToken_is401() throws Exception {
        mockMvc.perform(post("/api/pets")
                        .header("Authorization", "Bearer not-a-real-token")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_PET))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void postPet_withValidJwt_isAllowed() throws Exception {
        // jwt() (spring-security-test) puts an already-authenticated JWT
        // principal on the request, skipping signature checks. No CSRF token
        // is sent, which also proves CSRF is disabled.
        mockMvc.perform(post("/api/pets")
                        .with(jwt().jwt(j -> j.subject(USER_ID).claim("role", "USER")))
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_PET))
                .andExpect(status().isCreated());
    }

    @Test
    void getMine_withoutToken_is401() throws Exception {
        // Proves the /api/pets/mine rule is matched BEFORE GET /api/pets/** permitAll.
        mockMvc.perform(get("/api/pets/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().json("{\"error\":\"Authentication required\"}"));
    }

    @Test
    void getMine_withJwt_is200() throws Exception {
        when(petService.findMine(any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<PetResponse>(List.of(), 0, 10, 0, 0));

        mockMvc.perform(get("/api/pets/mine").with(jwt().jwt(j -> j.subject(USER_ID))))
                .andExpect(status().isOk());
    }
}
