package tn.fst.sms.integration;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Declarative HTTP client: "student-service" is resolved through Eureka and Spring Cloud LoadBalancer
 * picks one of its instances for each call. Wrapped by {@link ResilientStudentClient}.
 */
@FeignClient(name = "student-service", path = "/students")
public interface StudentClient {

	@GetMapping
	List<StudentSummary> getStudents();

	@GetMapping("/{studentId}")
	StudentSummary getStudent(@PathVariable Long studentId);
}
