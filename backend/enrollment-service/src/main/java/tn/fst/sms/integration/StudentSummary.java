package tn.fst.sms.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The part of student-service's {@code StudentResponse} that enrollment-service uses. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record StudentSummary(
		Long idStudent,
		String firstName,
		String lastName,
		String email,
		Long departmentId,
		String departmentName) {

	public String fullName() {
		return firstName + " " + lastName;
	}
}
