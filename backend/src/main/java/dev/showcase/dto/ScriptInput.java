package dev.showcase.dto;

import jakarta.validation.constraints.*;

public record ScriptInput(
        @NotBlank @Size(max = 160) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]*") String slug,
        @Min(1) @Max(100) int displayWeight,
        @Size(max = 255) String tagline,
        @Size(max = 1000) String flow,
        @Size(max = 512) String sourcePath,
        @NotBlank @Size(max = 4_000_000) String content,
        Boolean enabled) {

    public ScriptInput {
        if (tagline == null) tagline = "";
        if (flow == null) flow = "";
        if (sourcePath == null) sourcePath = "";
        if (enabled == null) enabled = true;
    }
}
