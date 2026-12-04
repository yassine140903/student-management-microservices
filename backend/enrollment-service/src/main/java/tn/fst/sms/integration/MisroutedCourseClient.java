package tn.fst.sms.integration;

import org.springframework.cloud.openfeign.FeignClient;

/** Same API as {@link CourseClient}, addressed to a misspelled service name (see {@link MisroutedStudentClient}). */
@FeignClient(name = "${sms.misroute.course-service-name:course-servce}", contextId = "misroutedCourseClient",
		primary = false, path = "/courses")
public interface MisroutedCourseClient extends CourseClient {
}
