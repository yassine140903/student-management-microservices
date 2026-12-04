package tn.fst.sms.integration;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Declarative HTTP client for course-service (Eureka + LoadBalancer). Wrapped by {@link ResilientCourseClient}. */
@FeignClient(name = "course-service", path = "/courses")
public interface CourseClient {

	@GetMapping
	List<CourseSummary> getCourses();

	@GetMapping("/{courseId}")
	CourseSummary getCourse(@PathVariable Long courseId);
}
