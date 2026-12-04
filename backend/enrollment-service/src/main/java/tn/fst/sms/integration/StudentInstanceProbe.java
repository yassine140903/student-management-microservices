package tn.fst.sms.integration;

import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/** Calls {@code /lb/whoami} on student-service: Spring Cloud LoadBalancer picks one of its instances per call. */
@FeignClient(name = "student-service", contextId = "studentInstanceProbe")
public interface StudentInstanceProbe {

	@GetMapping("/lb/whoami")
	Map<String, String> whoami();
}
