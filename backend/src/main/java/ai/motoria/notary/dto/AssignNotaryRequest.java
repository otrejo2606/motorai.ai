package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignNotaryRequest(@NotNull UUID notaryApplicationId) {
}
