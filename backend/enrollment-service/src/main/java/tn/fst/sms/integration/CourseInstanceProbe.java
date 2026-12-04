package tn.fst.sms.integration;

import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/** Calls {@code /lb/whoami} on course-service through Eureka and the load balancer. */
@FeignClient(name = "course-service", contextId = "courseInstanceProbe")
public interface CourseInstanceProbe {

	@GetMapping("/lb/whoami")
	Map<String, String> whoami();
}
