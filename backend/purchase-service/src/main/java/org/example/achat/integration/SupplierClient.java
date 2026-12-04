package org.example.achat.integration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "supplier-service", path = "/fournisseurs")
public interface SupplierClient {

	@GetMapping
	List<SupplierResponse> getSuppliers();

	@GetMapping("/{supplierId}")
	SupplierResponse getSupplier(@PathVariable Long supplierId);
}
