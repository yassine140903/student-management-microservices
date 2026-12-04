package org.example.achat.integration;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * Same API as {@link ProductClient}, but addressed to a misspelled service name, as a wrong value in
 * the configuration would be. Eureka has no such service, so every call fails fast. Used only while
 * the "network / URL misconfiguration" failure scenario is switched on.
 */
@FeignClient(name = "${achat.misroute.product-service-name:product-servce}", contextId = "misroutedProductClient", primary = false,
		path = "/produits")
public interface MisroutedProductClient extends ProductClient {
}
