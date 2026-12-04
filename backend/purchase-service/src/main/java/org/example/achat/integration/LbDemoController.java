package org.example.achat.integration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Shows client-side load balancing: purchase-service calls a downstream service {@code n} times
 * through Feign and reports which instance answered each call.
 */
@RestController
@RequestMapping("/lb")
public class LbDemoController {

	private static final int MAX_CALLS = 50;

	private final ProductInstanceProbe productProbe;
	private final SupplierInstanceProbe supplierProbe;

	public LbDemoController(
			ProductInstanceProbe productProbe,
			SupplierInstanceProbe supplierProbe) {
		this.productProbe = productProbe;
		this.supplierProbe = supplierProbe;
	}

	@GetMapping("/product-calls")
	public Map<String, Object> productCalls(@RequestParam(defaultValue = "10") int n) {
		return probe("product-service", n, productProbe::whoami);
	}

	@GetMapping("/supplier-calls")
	public Map<String, Object> supplierCalls(@RequestParam(defaultValue = "10") int n) {
		return probe("supplier-service", n, supplierProbe::whoami);
	}

	private static Map<String, Object> probe(String service, int n, Supplier<Map<String, String>> call) {
		int calls = Math.max(1, Math.min(n, MAX_CALLS));
		List<String> answeredBy = new ArrayList<>();
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (int i = 0; i < calls; i++) {
			String instance;
			try {
				instance = call.get().get("instanceId");
			} catch (RuntimeException e) {
				instance = "error: " + e.getClass().getSimpleName();
			}
			answeredBy.add(instance);
			counts.merge(instance, 1, Integer::sum);
		}
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("service", service);
		result.put("calls", calls);
		result.put("answeredBy", answeredBy);
		result.put("counts", counts);
		return result;
	}
}
