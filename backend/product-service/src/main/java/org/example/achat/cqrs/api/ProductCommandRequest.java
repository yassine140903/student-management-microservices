package org.example.achat.cqrs.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record ProductCommandRequest(
		@NotBlank String codeProduit,
		@NotBlank String libelleProduit,
		@PositiveOrZero float prix) {
}
