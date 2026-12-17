package dev.showcase.dto;

import jakarta.validation.constraints.*;

public record RepoInput(
        @NotBlank @Size(max = 160) String name,
        @Min(1) @Max(100) int displayWeight,
        @Size(max = 100) String language,
        @Size(max = 64) String pillClass,
        @NotNull @Pattern(regexp = "public|private") String visibility,
        @Size(max = 2048) String publicUrl,
        @Size(max = 255) String role,
        @Size(max = 2000) String description,
        @Size(max = 2000) String architecture,
        Boolean enabled) {

    public RepoInput {
        if (language == null) language = "";
        if (pillClass == null) pillClass = "";
        if (publicUrl == null) publicUrl = "";
        if (role == null) role = "";
        if (description == null) description = "";
        if (architecture == null) architecture = "";
        if (enabled == null) enabled = true;
    }
}
