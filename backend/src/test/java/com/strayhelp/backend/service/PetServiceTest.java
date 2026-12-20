package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetRequest;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.exception.PetNotFoundException;
import com.strayhelp.backend.model.Gender;
import com.strayhelp.backend.model.Pet;
import com.strayhelp.backend.model.PetSize;
import com.strayhelp.backend.model.PetStatus;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.PetRepository;
import com.strayhelp.backend.repository.UserRepository;
import com.strayhelp.backend.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Pure unit test: no Spring context, no database. Runs in milliseconds.
// @ExtendWith(MockitoExtension.class) lets JUnit 5 process the Mockito
// annotations below (and fails the test on unused stubs, keeping tests tidy).
@ExtendWith(MockitoExtension.class)
class PetServiceTest {

    // @Mock creates a fake repository: every method returns null/empty
    // unless we "stub" it with when(...).thenReturn(...).
    @Mock
    private PetRepository petRepository;

    @Mock
    private UserRepository userRepository;

    // @InjectMocks builds a real PetService and passes the mocks above into
    // its constructor - the same constructor injection Spring uses.
    @InjectMocks
    private PetService petService;

    // Three callers, as in the Postman scenario:
    private User asha;               // the owner of `pet`
    private CurrentUser ashaCaller;
    private CurrentUser raviCaller;  // another ordinary user
    private CurrentUser adminCaller; // an ADMIN who owns nothing

    private UUID petId;
    private Pet pet;                 // reported by Asha

    @BeforeEach
    void setUp() {
        asha = new User();
        asha.setId(UUID.randomUUID());
        asha.setName("Asha");
        asha.setEmail("asha@example.com");

        ashaCaller = new CurrentUser(asha.getId(), false);
        raviCaller = new CurrentUser(UUID.randomUUID(), false);
        adminCaller = new CurrentUser(UUID.randomUUID(), true);

        petId = UUID.randomUUID();
        pet = samplePet(petId);
        pet.setReportedBy(asha);
    }

    // ---------- create ----------

    @Test
    void create_setsReporterFromCaller_andExposesOnlyIdAndName() {
        when(userRepository.getReferenceById(asha.getId())).thenReturn(asha);
        stubSaveAndFlush();

        PetResponse response = petService.create(validRequest(), ashaCaller);

        ArgumentCaptor<Pet> saved = ArgumentCaptor.forClass(Pet.class);
        verify(petRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getReportedBy()).isSameAs(asha);
        assertThat(saved.getValue().getStatus()).isEqualTo(PetStatus.REPORTED);

        assertThat(response.getReportedBy().getId()).isEqualTo(asha.getId());
        assertThat(response.getReportedBy().getName()).isEqualTo("Asha");
    }

    @Test
    void create_returnsTimestampsSetDuringFlush() {
        when(userRepository.getReferenceById(asha.getId())).thenReturn(asha);
        // Simulate what Hibernate does when the INSERT is flushed: generate
        // the id and fill @CreationTimestamp/@UpdateTimestamp on the entity.
        // A mock can't run real Hibernate, so this test proves the other half:
        // create() flushes and builds the response from the flushed entity.
        Instant now = Instant.now();
        when(petRepository.saveAndFlush(any(Pet.class))).thenAnswer(inv -> {
            Pet p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            p.setCreatedAt(now);
            p.setUpdatedAt(now);
            return p;
        });

        PetResponse response = petService.create(validRequest(), ashaCaller);

        assertThat(response.getId()).isNotNull();
        assertThat(response.getCreatedAt()).isEqualTo(now);
        assertThat(response.getUpdatedAt()).isEqualTo(now);
        // plain save() would defer the INSERT (and the timestamps) to commit
        verify(petRepository, never()).save(any(Pet.class));
    }

    // ---------- update (PUT) ----------

    @Test
    void updatePet_owner_canUpdate_andStatusUnchanged() {
        stubFindPet();
        stubSaveAndFlush();

        PetResponse response = petService.updatePet(petId, validRequest(), ashaCaller);

        assertThat(response.getName()).isEqualTo("Bruno");
        assertThat(response.getLocation()).isEqualTo("Kothrud, Pune");
        // status is server-owned: a full update must not change it
        assertThat(response.getStatus()).isEqualTo(PetStatus.REPORTED);
        // saveAndFlush is what makes the response carry the fresh updatedAt
        verify(petRepository).saveAndFlush(pet);
    }

    @Test
    void updatePet_otherUser_isDenied_andNothingSaved() {
        stubFindPet();

        assertThatThrownBy(() -> petService.updatePet(petId, validRequest(), raviCaller))
                .isInstanceOf(AccessDeniedException.class);

        verify(petRepository, never()).saveAndFlush(any(Pet.class));
        assertThat(pet.getName()).isEqualTo("Sheru");   // entity untouched
    }

    @Test
    void updatePet_admin_canUpdateAnyonesPet() {
        stubFindPet();
        stubSaveAndFlush();

        PetResponse response = petService.updatePet(petId, validRequest(), adminCaller);

        assertThat(response.getName()).isEqualTo("Bruno");
    }

    @Test
    void updatePet_ownerlessPet_nonAdminDenied_adminAllowed() {
        pet.setReportedBy(null);   // a pre-Phase-5 pet
        stubFindPet();
        stubSaveAndFlush();

        assertThatThrownBy(() -> petService.updatePet(petId, validRequest(), ashaCaller))
                .isInstanceOf(AccessDeniedException.class);

        PetResponse response = petService.updatePet(petId, validRequest(), adminCaller);
        assertThat(response.getReportedBy()).isNull();
    }

    @Test
    void updatePet_unknownId_throwsNotFound() {
        when(petRepository.findById(petId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.updatePet(petId, validRequest(), adminCaller))
                .isInstanceOf(PetNotFoundException.class)
                .hasMessageContaining(petId.toString());
    }

    // ---------- delete ----------

    @Test
    void deletePet_owner_canDelete() {
        stubFindPet();

        petService.deletePet(petId, ashaCaller);

        verify(petRepository).delete(pet);
    }

    @Test
    void deletePet_otherUser_isDenied() {
        stubFindPet();

        assertThatThrownBy(() -> petService.deletePet(petId, raviCaller))
                .isInstanceOf(AccessDeniedException.class);

        // any(Pet.class), not any(): JpaSpecificationExecutor also has a
        // delete(DeleteSpecification) overload, so an untyped matcher is ambiguous.
        verify(petRepository, never()).delete(any(Pet.class));
    }

    @Test
    void deletePet_admin_canDeleteAnyonesPet() {
        stubFindPet();

        petService.deletePet(petId, adminCaller);

        verify(petRepository).delete(pet);
    }

    @Test
    void deletePet_ownerlessPet_nonAdminDenied() {
        pet.setReportedBy(null);
        stubFindPet();

        assertThatThrownBy(() -> petService.deletePet(petId, ashaCaller))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void deletePet_unknownId_throwsNotFound() {
        when(petRepository.findById(petId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.deletePet(petId, adminCaller))
                .isInstanceOf(PetNotFoundException.class);
    }

    // ---------- status (PATCH) ----------

    // @ParameterizedTest runs this once per listed enum value.
    @ParameterizedTest
    @EnumSource(value = PetStatus.class, names = {"VERIFIED", "CLOSED"})
    void updateStatus_ownerCannotSetAdminOnlyStatus(PetStatus adminOnly) {
        stubFindPet();

        assertThatThrownBy(() -> petService.updateStatus(petId, adminOnly, ashaCaller))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(pet.getStatus()).isEqualTo(PetStatus.REPORTED);
    }

    @Test
    void updateStatus_owner_canSetRescued() {
        stubFindPet();
        stubSaveAndFlush();

        PetResponse response = petService.updateStatus(petId, PetStatus.RESCUED, ashaCaller);

        assertThat(response.getStatus()).isEqualTo(PetStatus.RESCUED);
        assertThat(response.getName()).isEqualTo("Sheru");
        verify(petRepository).saveAndFlush(pet);
    }

    @Test
    void updateStatus_otherUser_cannotSetRescued() {
        stubFindPet();

        assertThatThrownBy(() -> petService.updateStatus(petId, PetStatus.RESCUED, raviCaller))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void updateStatus_admin_canSetVerified() {
        stubFindPet();
        stubSaveAndFlush();

        PetResponse response = petService.updateStatus(petId, PetStatus.VERIFIED, adminCaller);

        assertThat(response.getStatus()).isEqualTo(PetStatus.VERIFIED);
    }

    @Test
    void updateStatus_unknownId_throwsNotFound() {
        when(petRepository.findById(petId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.updateStatus(petId, PetStatus.VERIFIED, adminCaller))
                .isInstanceOf(PetNotFoundException.class);
    }

    // ---------- reads ----------

    @Test
    void getById_unknownId_throwsNotFound() {
        when(petRepository.findById(petId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.getById(petId))
                .isInstanceOf(PetNotFoundException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void search_clampsSize_sortsNewestFirst_andMapsToPageResponse() {
        // ArgumentCaptor records the Pageable the service passed to the repository
        // so we can assert on it afterwards.
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        when(petRepository.findAll(any(Specification.class), pageableCaptor.capture()))
                .thenAnswer(invocation -> {
                    Pageable p = invocation.getArgument(1);
                    Page<Pet> page = new PageImpl<>(List.of(pet), p, 1);
                    return page;
                });

        PageResponse<PetResponse> result = petService.search(null, "dog", null, 0, 500);

        Pageable used = pageableCaptor.getValue();
        assertThat(used.getPageSize()).isEqualTo(PetService.MAX_PAGE_SIZE);
        assertThat(used.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getReportedBy().getName()).isEqualTo("Asha");
        assertThat(result.getPage()).isZero();
        assertThat(result.getSize()).isEqualTo(PetService.MAX_PAGE_SIZE);
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getTotalPages()).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findMine_usesSamePagingAndOrder() {
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        when(petRepository.findAll(any(Specification.class), pageableCaptor.capture()))
                .thenAnswer(invocation -> new PageImpl<>(List.of(pet), invocation.getArgument(1), 1));

        PageResponse<PetResponse> result = petService.findMine(ashaCaller, 0, 10);

        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(10);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(result.getContent()).hasSize(1);
    }

    // ---------- helpers ----------

    private void stubFindPet() {
        when(petRepository.findById(petId)).thenReturn(Optional.of(pet));
    }

    // The mock's saveAndFlush() would return null by default; make it
    // hand back the same entity it was given, like the real one does.
    private void stubSaveAndFlush() {
        when(petRepository.saveAndFlush(any(Pet.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PetRequest validRequest() {
        PetRequest request = new PetRequest();
        request.setName("Bruno");
        request.setSpecies("Dog");
        request.setGender(Gender.MALE);
        request.setSize(PetSize.LARGE);
        request.setDescription("Friendly, limps on left leg");
        request.setLocation("Kothrud, Pune");
        request.setContactPhone("+919999999999");
        return request;
    }

    private Pet samplePet(UUID id) {
        Pet pet = new Pet();
        pet.setId(id);
        pet.setName("Sheru");
        pet.setSpecies("Dog");
        pet.setGender(Gender.UNKNOWN);
        pet.setSize(PetSize.MEDIUM);
        pet.setDescription("Brown stray near the bus stop");
        pet.setLocation("Shivajinagar, Pune");
        pet.setContactPhone("+911234567890");
        pet.setStatus(PetStatus.REPORTED);
        return pet;
    }
}
