package org.example.achat.integration;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.example.achat.facture.dto.ProductResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class ResilientProductClient {

	private final ProductClient productClient;

	public ResilientProductClient(ProductClient productClient) {
		this.productClient = productClient;
	}

	@Retry(name = "productClient", fallbackMethod = "getProductFallback")
	@CircuitBreaker(name = "productClient")
	public ProductResponse getProduct(Long productId) {
		return productClient.getProduct(productId);
	}

	@Retry(name = "productClient", fallbackMethod = "getProductsFallback")
	@CircuitBreaker(name = "productClient")
	public List<ProductResponse> getProducts() {
		return productClient.getProducts();
	}

	private ProductResponse getProductFallback(Long productId, Throwable cause) {
		if (cause instanceof FeignException.NotFound) {
			throw new ProductNotFoundException(productId, cause);
		}
		log.warn("Product service unavailable while retrieving product {}", productId, cause);
		throw new ProductServiceUnavailableException(cause);
	}

	private List<ProductResponse> getProductsFallback(Throwable cause) {
		log.warn("Product service unavailable while retrieving products", cause);
		throw new ProductServiceUnavailableException(cause);
	}
}
