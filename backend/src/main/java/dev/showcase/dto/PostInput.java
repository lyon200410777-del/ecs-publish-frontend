package dev.showcase.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record PostInput(
        @NotBlank @Size(max = 160) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]*") String slug,
        @NotBlank @Size(max = 255) String title,
        @Size(max = 1000) String excerpt,
        @NotBlank @Size(max = 4_000_000) String contentMd,
        @Size(max = 255) String coverKey,
        @Size(max = 64) String pillClass,
        @NotNull @Pattern(regexp = "DRAFT|PUBLISHED") String status,
        @Min(1) @Max(100) int displayWeight,
        boolean includeTopology,
        @Size(max = 160) @Pattern(regexp = "[A-Za-z0-9_-]*") String scriptSlug,
        Instant publishedAt) {

    public PostInput {
        if (excerpt == null) excerpt = "";
        if (coverKey == null) coverKey = "";
        if (pillClass == null) pillClass = "";
        if (scriptSlug == null) scriptSlug = "";
    }
}
