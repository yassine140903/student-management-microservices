package org.example.achat.facture.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.Date;
import java.util.List;

public record CreateFactureRequest(
		@NotNull Date dateCreationFacture,
		Boolean archivee,
		@NotEmpty List<@Valid DetailRequest> detailsFacture,
		Long fournisseurId) {

	public record DetailRequest(
			@NotNull @Positive Integer qteCommandee,
			@NotNull @PositiveOrZero Integer pourcentageRemise,
			@NotNull @Valid ProductReference produit) {
	}

	public record ProductReference(@NotNull @Positive Long idProduit) {
	}
}
