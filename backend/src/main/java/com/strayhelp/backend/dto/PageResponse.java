package com.strayhelp.backend.dto;

import lombok.Getter;
import org.springframework.data.domain.Page;

import java.util.List;

// Our own, stable JSON shape for paginated results.
// We deliberately do NOT return Spring Data's Page<T> from controllers:
// its JSON form is an implementation detail (Spring itself warns that it is
// not guaranteed to stay stable) and it leaks extra fields like "pageable"
// and "sort". This class exposes exactly the five fields the frontend needs.
//
// <T> is a generic type parameter: PageResponse<PetResponse> holds a list of
// PetResponse, and the same class can be reused later for other resources.
@Getter
public class PageResponse<T> {

    private final List<T> content;      // the items on this page
    private final int page;             // zero-based page index
    private final int size;             // requested page size
    private final long totalElements;   // total matching rows across all pages
    private final int totalPages;       // how many pages exist at this size

    public PageResponse(List<T> content, int page, int size, long totalElements, int totalPages) {
        this.content = content;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
    }

    // Convenience factory: copies the numbers out of a Spring Page.
    // Mapping entities -> DTOs is still done by the caller (the service),
    // so this class stays free of any entity knowledge.
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
