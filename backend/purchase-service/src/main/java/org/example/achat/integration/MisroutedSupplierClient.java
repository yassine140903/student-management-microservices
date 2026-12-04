package org.example.achat.integration;

import org.springframework.cloud.openfeign.FeignClient;

/** Same API as {@link SupplierClient}, addressed to a misspelled service name (see {@link MisroutedProductClient}). */
@FeignClient(name = "${achat.misroute.supplier-service-name:supplier-servce}", contextId = "misroutedSupplierClient", primary = false,
		path = "/fournisseurs")
public interface MisroutedSupplierClient extends SupplierClient {
}
