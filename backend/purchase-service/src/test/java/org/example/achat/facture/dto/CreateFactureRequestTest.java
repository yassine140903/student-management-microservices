package org.example.achat.facture.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreateFactureRequestTest {

	@Test
	void acceptsInvoiceDetailsWithOnlyProductId() throws Exception {
		String json = """
				{
				  "dateCreationFacture": "2026-11-22",
				  "archivee": false,
				  "detailsFacture": [
				    {
				      "qteCommandee": 2,
				      "pourcentageRemise": 0,
				      "produit": {
				        "idProduit": 4
				      }
				    }
				  ]
				}
				""";

		CreateFactureRequest request = new ObjectMapper().readValue(json, CreateFactureRequest.class);

		assertEquals(4L, request.detailsFacture().get(0).produit().idProduit());
	}
}
