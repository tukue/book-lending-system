package se.lexicon.springboot_practice.config;

import java.net.URI;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("library.ai")
public record AiProperties(
        @DefaultValue("false") boolean enabled,
        @NotBlank @Pattern(regexp = "[a-z][a-z0-9-]*") @DefaultValue("ollama") String provider,
        @NotNull @DefaultValue("http://localhost:11434") URI baseUrl,
        @NotBlank @Size(max = 128) @DefaultValue("mistral:7b") String model,
        @Min(1) @Max(30) @DefaultValue("5") int connectTimeoutSeconds,
        @Min(1) @Max(300) @DefaultValue("60") int readTimeoutSeconds,
        @Min(1) @Max(4096) @DefaultValue("512") int maxOutputTokens,
        @DecimalMin("0.0") @DecimalMax("2.0") @DefaultValue("0.2") double temperature) {

    @AssertTrue(message = "base-url must be an HTTP(S) URL with a host and without credentials, query, or fragment")
    public boolean isBaseUrlValid() {
        return baseUrl != null
                && ("http".equalsIgnoreCase(baseUrl.getScheme()) || "https".equalsIgnoreCase(baseUrl.getScheme()))
                && baseUrl.getHost() != null
                && baseUrl.getUserInfo() == null
                && baseUrl.getQuery() == null
                && baseUrl.getFragment() == null;
    }
}
