package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetRequest;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.exception.PetNotFoundException;
import com.strayhelp.backend.model.Gender;
import com.strayhelp.backend.model.Pet;
import com.strayhelp.backend.model.PetSize;
import com.strayhelp.backend.model.PetStatus;
import com.strayhelp.backend.repository.PetRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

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

    // @Mock creates a fake PetRepository: every method returns null/empty
    // unless we "stub" it with when(...).thenReturn(...).
    @Mock
    private PetRepository petRepository;

    // @InjectMocks builds a real PetService and passes the mock above into
    // its constructor - the same constructor injection Spring uses.
    @InjectMocks
    private PetService petService;

    @Test
    void updatePet_copiesEditableFields_andKeepsStatus() {
        UUID id = UUID.randomUUID();
        Pet existing = samplePet(id);
        when(petRepository.findById(id)).thenReturn(Optional.of(existing));
        // The mock's saveAndFlush() would return null by default; make it
        // hand back the same entity it was given, like the real one does.
        when(petRepository.saveAndFlush(any(Pet.class))).thenAnswer(inv -> inv.getArgument(0));

        PetRequest request = new PetRequest();
        request.setName("Bruno");
        request.setSpecies("Dog");
        request.setGender(Gender.MALE);
        request.setSize(PetSize.LARGE);
        request.setDescription("Friendly, limps on left leg");
        request.setLocation("Kothrud, Pune");
        request.setContactPhone("+919999999999");

        PetResponse response = petService.updatePet(id, request);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getName()).isEqualTo("Bruno");
        assertThat(response.getSize()).isEqualTo(PetSize.LARGE);
        assertThat(response.getLocation()).isEqualTo("Kothrud, Pune");
        // status is server-owned: a full update must not change it
        assertThat(response.getStatus()).isEqualTo(PetStatus.REPORTED);
        // saveAndFlush is what makes the response carry the fresh updatedAt
        verify(petRepository).saveAndFlush(existing);
    }

    @Test
    void updatePet_unknownId_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(petRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.updatePet(id, new PetRequest()))
                .isInstanceOf(PetNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void updateStatus_changesOnlyStatus() {
        UUID id = UUID.randomUUID();
        Pet existing = samplePet(id);
        when(petRepository.findById(id)).thenReturn(Optional.of(existing));
        // The mock's saveAndFlush() would return null by default; make it
        // hand back the same entity it was given, like the real one does.
        when(petRepository.saveAndFlush(any(Pet.class))).thenAnswer(inv -> inv.getArgument(0));

        PetResponse response = petService.updateStatus(id, PetStatus.VERIFIED);

        assertThat(response.getStatus()).isEqualTo(PetStatus.VERIFIED);
        assertThat(response.getName()).isEqualTo("Sheru");
        assertThat(existing.getStatus()).isEqualTo(PetStatus.VERIFIED);
        verify(petRepository).saveAndFlush(existing);
    }

    @Test
    void updateStatus_unknownId_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(petRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.updateStatus(id, PetStatus.VERIFIED))
                .isInstanceOf(PetNotFoundException.class);
    }

    @Test
    void getById_unknownId_throwsNotFound() {
        UUID id = UUID.randomUUID();
        when(petRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.getById(id))
                .isInstanceOf(PetNotFoundException.class);
    }

    @Test
    void deletePet_unknownId_throwsNotFound_andDeletesNothing() {
        UUID id = UUID.randomUUID();
        when(petRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> petService.deletePet(id))
                .isInstanceOf(PetNotFoundException.class);
        // any(Pet.class), not any(): JpaSpecificationExecutor also has a
        // delete(DeleteSpecification) overload, so an untyped matcher is ambiguous.
        verify(petRepository, never()).delete(any(Pet.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void search_clampsSize_sortsNewestFirst_andMapsToPageResponse() {
        Pet pet = samplePet(UUID.randomUUID());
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
        assertThat(result.getPage()).isZero();
        assertThat(result.getSize()).isEqualTo(PetService.MAX_PAGE_SIZE);
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getTotalPages()).isEqualTo(1);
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
