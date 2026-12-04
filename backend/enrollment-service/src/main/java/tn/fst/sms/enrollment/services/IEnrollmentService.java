package tn.fst.sms.enrollment.services;

import java.util.List;

import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;

public interface IEnrollmentService {

	/** Both filters are optional. */
	List<EnrollmentResponse> getEnrollments(Long studentId, Long courseId);

	EnrollmentResponse getEnrollment(Long idEnrollment);

	EnrollmentDetailsResponse getEnrollmentDetails(Long idEnrollment);

	EnrollmentResponse createEnrollment(EnrollmentRequest request);

	EnrollmentResponse updateEnrollment(Long idEnrollment, EnrollmentRequest request);

	void deleteEnrollment(Long idEnrollment);
}
