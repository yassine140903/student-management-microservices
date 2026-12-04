package org.example.achat.config;

import org.example.achat.facture.dto.ProductResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PurchaseDataSeederTest {

	@Test
	void duplicateProductCodesUseTheLowestIdForSeedData() {
		ProductResponse duplicate = new ProductResponse(4L, "123", "Duplicate", 70.0f, 2L, null);
		ProductResponse first = new ProductResponse(3L, "123", "Original", 500.0f, 1L, null);

		var products = PurchaseDataSeeder.indexProductsByCode(List.of(duplicate, first));

		assertEquals(first, products.get("123"));
	}
}
