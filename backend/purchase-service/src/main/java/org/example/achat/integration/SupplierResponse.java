package org.example.achat.integration;

import java.util.Set;

public record SupplierResponse(
		Long idFournisseur,
		String code,
		String libelle,
		String categorieFournisseur,
		Long detailFournisseurId,
		Set<Long> secteurActiviteIds) {
}
