package tn.fst.sms.integration;

import org.springframework.cloud.openfeign.FeignClient;

/**
 * Same API as {@link StudentClient}, but addressed to a misspelled service name, as a wrong value in the
 * configuration would be. Eureka has no such service, so every call fails fast. Used only while the
 * "network / URL misconfiguration" failure scenario is switched on.
 */
@FeignClient(name = "${sms.misroute.student-service-name:student-servce}", contextId = "misroutedStudentClient",
		primary = false, path = "/students")
public interface MisroutedStudentClient extends StudentClient {
}
