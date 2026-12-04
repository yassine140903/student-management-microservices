package org.example.achat.integration;

import org.example.achat.facture.dto.ProductResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "product-service", path = "/produits")
public interface ProductClient {

	@GetMapping
	List<ProductResponse> getProducts();

	@GetMapping("/{productId}")
	ProductResponse getProduct(@PathVariable Long productId);
}
