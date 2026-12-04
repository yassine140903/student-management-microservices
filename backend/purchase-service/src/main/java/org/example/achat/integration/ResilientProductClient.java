package org.example.achat.integration;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.example.achat.facture.dto.ProductResponse;
import org.example.achat.platform.chaos.ChaosState;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Calls product-service through Feign with Retry (3 attempts, 500 ms) and a CircuitBreaker,
 * configured as {@code productClient} in config-repo/purchase-service.yml.
 */
@Service
@Slf4j
public class ResilientProductClient {

	private final ProductClient productClient;
	private final MisroutedProductClient misroutedProductClient;
	private final ObjectProvider<ChaosState> chaosState;

	public ResilientProductClient(
			ProductClient productClient,
			MisroutedProductClient misroutedProductClient,
			ObjectProvider<ChaosState> chaosState) {
		this.productClient = productClient;
		this.misroutedProductClient = misroutedProductClient;
		this.chaosState = chaosState;
	}

	@Retry(name = "productClient", fallbackMethod = "getProductFallback")
	@CircuitBreaker(name = "productClient")
	public ProductResponse getProduct(Long productId) {
		return client().getProduct(productId);
	}

	@Retry(name = "productClient", fallbackMethod = "getProductsFallback")
	@CircuitBreaker(name = "productClient")
	public List<ProductResponse> getProducts() {
		return client().getProducts();
	}

	private ProductClient client() {
		ChaosState state = chaosState.getIfAvailable();
		return state != null && state.get().misroute() ? misroutedProductClient : productClient;
	}

	private ProductResponse getProductFallback(Long productId, Throwable cause) {
		if (cause instanceof FeignException.NotFound) {
			throw new ProductNotFoundException(productId, cause);
		}
		log.warn("Product service unavailable while retrieving product {}: {}", productId, cause.toString());
		throw new ProductServiceUnavailableException(cause);
	}

	private List<ProductResponse> getProductsFallback(Throwable cause) {
		log.warn("Product service unavailable while retrieving products: {}", cause.toString());
		throw new ProductServiceUnavailableException(cause);
	}
}
