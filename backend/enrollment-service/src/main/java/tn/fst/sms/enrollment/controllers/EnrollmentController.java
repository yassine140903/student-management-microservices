package tn.fst.sms.enrollment.controllers;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.services.IEnrollmentService;

@RestController
@RequestMapping("/enrollments")
@Tag(name = "Enrollments", description = "Checks students and courses through Feign (Retry + CircuitBreaker)")
public class EnrollmentController {

	private final IEnrollmentService enrollmentService;

	public EnrollmentController(IEnrollmentService enrollmentService) {
		this.enrollmentService = enrollmentService;
	}

	@GetMapping
	@Operation(summary = "List enrollments (optional filters); rows are flagged degraded if a service is down")
	public List<EnrollmentResponse> getAll(@RequestParam(required = false) Long studentId,
			@RequestParam(required = false) Long courseId) {
		return enrollmentService.getEnrollments(studentId, courseId);
	}

	@GetMapping("/{id}")
	public EnrollmentResponse getOne(@PathVariable Long id) {
		return enrollmentService.getEnrollment(id);
	}

	@GetMapping("/{id}/details")
	@Operation(summary = "Enrollment with the student and the course, read from their services")
	public EnrollmentDetailsResponse getDetails(@PathVariable Long id) {
		return enrollmentService.getEnrollmentDetails(id);
	}

	@PostMapping
	@Operation(summary = "Enroll a student: 404 if the student or course is unknown, 503 if a service is down")
	public ResponseEntity<EnrollmentResponse> create(@Valid @RequestBody EnrollmentRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.createEnrollment(request));
	}

	@PutMapping("/{id}")
	public EnrollmentResponse update(@PathVariable Long id, @Valid @RequestBody EnrollmentRequest request) {
		return enrollmentService.updateEnrollment(id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		enrollmentService.deleteEnrollment(id);
		return ResponseEntity.noContent().build();
	}
}
