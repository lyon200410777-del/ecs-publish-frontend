package dev.showcase.dto;

import jakarta.validation.constraints.*;

public record ReleaseInput(
        @NotBlank @Size(max = 100) String version,
        @Size(max = 255) String imageDigest,
        @NotNull @Pattern(regexp = "live|ok|rolled_back|failed") String status,
        @PositiveOrZero int durationSec,
        @Size(max = 1000) String note) {

    public ReleaseInput {
        if (imageDigest == null) imageDigest = "";
        if (note == null) note = "";
    }
}
