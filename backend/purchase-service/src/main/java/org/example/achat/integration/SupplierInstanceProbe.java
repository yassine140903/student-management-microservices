package org.example.achat.integration;

import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Calls the {@code /lb/whoami} probe of supplier-service. Feign resolves the service name through Eureka
 * and Spring Cloud LoadBalancer picks one instance per call.
 */
@FeignClient(name = "supplier-service", contextId = "supplierInstanceProbe")
public interface SupplierInstanceProbe {

	@GetMapping("/lb/whoami")
	Map<String, String> whoami();
}
