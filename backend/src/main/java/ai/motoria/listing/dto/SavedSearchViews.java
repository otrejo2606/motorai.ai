package ai.motoria.listing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Saved searches (add-captacion-mercado D4). */
public final class SavedSearchViews {

    private SavedSearchViews() {
    }

    public record SavedSearchItem(UUID id, String name, Map<String, List<String>> params, boolean active,
                                  Instant createdAt, Instant lastCheckedAt) {
    }

    public record CreateSavedSearch(@NotBlank @Size(max = 80) String name,
                                    @NotNull @Size(max = 40) Map<String, List<String>> params) {
    }

    public record UpdateSavedSearch(@Size(min = 1, max = 80) String name, Boolean active) {
    }
}
