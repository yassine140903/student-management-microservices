package org.example.achat.integration;

import java.util.List;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.example.achat.platform.chaos.ChaosState;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * Calls supplier-service through Feign with Retry (3 attempts, 500 ms) and a CircuitBreaker,
 * configured as {@code supplierClient} in config-repo/purchase-service.yml. A missing supplier
 * stays a 404; any other failure becomes a 503 instead of a raw Feign error.
 */
@Service
@Slf4j
public class ResilientSupplierClient {

	private final SupplierClient supplierClient;
	private final MisroutedSupplierClient misroutedSupplierClient;
	private final ObjectProvider<ChaosState> chaosState;

	public ResilientSupplierClient(
			SupplierClient supplierClient,
			MisroutedSupplierClient misroutedSupplierClient,
			ObjectProvider<ChaosState> chaosState) {
		this.supplierClient = supplierClient;
		this.misroutedSupplierClient = misroutedSupplierClient;
		this.chaosState = chaosState;
	}

	@Retry(name = "supplierClient", fallbackMethod = "getSupplierFallback")
	@CircuitBreaker(name = "supplierClient")
	public SupplierResponse getSupplier(Long supplierId) {
		return client().getSupplier(supplierId);
	}

	@Retry(name = "supplierClient", fallbackMethod = "getSuppliersFallback")
	@CircuitBreaker(name = "supplierClient")
	public List<SupplierResponse> getSuppliers() {
		return client().getSuppliers();
	}

	private SupplierClient client() {
		ChaosState state = chaosState.getIfAvailable();
		return state != null && state.get().misroute() ? misroutedSupplierClient : supplierClient;
	}

	private SupplierResponse getSupplierFallback(Long supplierId, Throwable cause) {
		if (cause instanceof FeignException.NotFound) {
			throw new SupplierNotFoundException(supplierId, cause);
		}
		log.warn("Supplier service unavailable while retrieving supplier {}: {}", supplierId, cause.toString());
		throw new SupplierServiceUnavailableException(cause);
	}

	private List<SupplierResponse> getSuppliersFallback(Throwable cause) {
		log.warn("Supplier service unavailable while retrieving suppliers: {}", cause.toString());
		throw new SupplierServiceUnavailableException(cause);
	}
}
