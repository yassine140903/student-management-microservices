package tn.fst.sms.enrollment.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import tn.fst.sms.enrollment.dto.EnrollmentDetailsResponse;
import tn.fst.sms.enrollment.dto.EnrollmentRequest;
import tn.fst.sms.enrollment.dto.EnrollmentResponse;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.exceptions.AlreadyEnrolledException;
import tn.fst.sms.enrollment.exceptions.EnrollmentNotFoundException;
import tn.fst.sms.enrollment.mappers.EnrollmentMapper;
import tn.fst.sms.enrollment.repositories.EnrollmentRepository;
import tn.fst.sms.integration.CourseNotFoundException;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.ResilientCourseClient;
import tn.fst.sms.integration.ResilientStudentClient;
import tn.fst.sms.integration.StudentNotFoundException;
import tn.fst.sms.integration.StudentSummary;
import tn.fst.sms.web.DependencyUnavailableException;

/**
 * Enrollments refer to a student (student-service) and a course (course-service) by id.
 * <ul>
 * <li>Writes check both through Feign first. Unknown id: 404. Service down (after the retries, or circuit
 * open): 503, and nothing is saved, because an enrollment must never point to a student or course that
 * was not checked.</li>
 * <li>Reads degrade instead: when a service cannot answer, enrollments are still returned, without the
 * names, with {@code degraded = true}.</li>
 * </ul>
 * No {@code @Transactional} here on purpose: a database transaction must not stay open during remote calls.
 */
@Service
@Slf4j
public class EnrollmentService implements IEnrollmentService {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "enrollmentDate", "idEnrollment");

	private final EnrollmentRepository enrollmentRepository;
	private final ResilientStudentClient studentClient;
	private final ResilientCourseClient courseClient;
	private final Clock clock;

	public EnrollmentService(EnrollmentRepository enrollmentRepository, ResilientStudentClient studentClient,
			ResilientCourseClient courseClient, Clock clock) {
		this.enrollmentRepository = enrollmentRepository;
		this.studentClient = studentClient;
		this.courseClient = courseClient;
		this.clock = clock;
	}

	@Override
	public List<EnrollmentResponse> getEnrollments(Long studentId, Long courseId) {
		List<Enrollment> enrollments;
		if (studentId != null && courseId != null) {
			enrollments = enrollmentRepository.findByStudentIdAndCourseId(studentId, courseId, NEWEST_FIRST);
		} else if (studentId != null) {
			enrollments = enrollmentRepository.findByStudentId(studentId, NEWEST_FIRST);
		} else if (courseId != null) {
			enrollments = enrollmentRepository.findByCourseId(courseId, NEWEST_FIRST);
		} else {
			enrollments = enrollmentRepository.findAll(NEWEST_FIRST);
		}
		if (enrollments.isEmpty()) {
			return List.of();
		}
		// Two remote calls for the whole list (not two per row).
		Lookup<StudentSummary> students = lookup(studentClient::getStudents, StudentSummary::idStudent);
		Lookup<CourseSummary> courses = lookup(courseClient::getCourses, CourseSummary::idCourse);
		boolean degraded = students.unavailable() || courses.unavailable();
		return enrollments.stream()
				.map(e -> EnrollmentMapper.toResponse(e, students.byId().get(e.getStudentId()),
						courses.byId().get(e.getCourseId()), degraded))
				.toList();
	}

	@Override
	public EnrollmentResponse getEnrollment(Long idEnrollment) {
		Enrollment enrollment = find(idEnrollment);
		Related related = related(enrollment);
		return EnrollmentMapper.toResponse(enrollment, related.student(), related.course(), related.degraded());
	}

	@Override
	public EnrollmentDetailsResponse getEnrollmentDetails(Long idEnrollment) {
		Enrollment enrollment = find(idEnrollment);
		Related related = related(enrollment);
		return EnrollmentMapper.toDetails(enrollment, related.student(), related.course(), related.degraded());
	}

	@Override
	public EnrollmentResponse createEnrollment(EnrollmentRequest request) {
		Enrollment enrollment = new Enrollment();
		EnrollmentMapper.applyToEntity(request, enrollment, clock);
		StudentSummary student = studentClient.getStudent(enrollment.getStudentId());
		CourseSummary course = courseClient.getCourse(enrollment.getCourseId());
		if (enrollment.getStatus() == Status.ACTIVE && enrollmentRepository.existsByStudentIdAndCourseIdAndStatus(
				enrollment.getStudentId(), enrollment.getCourseId(), Status.ACTIVE)) {
			throw new AlreadyEnrolledException(enrollment.getStudentId(), enrollment.getCourseId());
		}
		Enrollment saved = enrollmentRepository.save(enrollment);
		log.info("Enrolled student {} in course {} (enrollment {})", saved.getStudentId(), saved.getCourseId(),
				saved.getIdEnrollment());
		return EnrollmentMapper.toResponse(saved, student, course, false);
	}

	@Override
	public EnrollmentResponse updateEnrollment(Long idEnrollment, EnrollmentRequest request) {
		Enrollment enrollment = find(idEnrollment);
		LocalDate storedDate = enrollment.getEnrollmentDate();
		EnrollmentMapper.applyToEntity(request, enrollment, clock);
		if (request.enrollmentDate() == null) {
			// Keep the stored date rather than resetting it to today.
			enrollment.setEnrollmentDate(storedDate);
		}
		StudentSummary student = studentClient.getStudent(enrollment.getStudentId());
		CourseSummary course = courseClient.getCourse(enrollment.getCourseId());
		if (enrollment.getStatus() == Status.ACTIVE
				&& enrollmentRepository.existsByStudentIdAndCourseIdAndStatusAndIdEnrollmentNot(
						enrollment.getStudentId(), enrollment.getCourseId(), Status.ACTIVE, idEnrollment)) {
			throw new AlreadyEnrolledException(enrollment.getStudentId(), enrollment.getCourseId());
		}
		Enrollment saved = enrollmentRepository.save(enrollment);
		log.info("Updated enrollment {}", idEnrollment);
		return EnrollmentMapper.toResponse(saved, student, course, false);
	}

	@Override
	public void deleteEnrollment(Long idEnrollment) {
		if (!enrollmentRepository.existsById(idEnrollment)) {
			throw new EnrollmentNotFoundException(idEnrollment);
		}
		enrollmentRepository.deleteById(idEnrollment);
		log.info("Deleted enrollment {}", idEnrollment);
	}

	private Enrollment find(Long idEnrollment) {
		return enrollmentRepository.findById(idEnrollment)
				.orElseThrow(() -> new EnrollmentNotFoundException(idEnrollment));
	}

	/** Student and course of one enrollment. A deleted student/course gives null; a service that is down too, plus degraded. */
	private Related related(Enrollment enrollment) {
		boolean degraded = false;
		StudentSummary student = null;
		CourseSummary course = null;
		try {
			student = studentClient.getStudent(enrollment.getStudentId());
		} catch (StudentNotFoundException e) {
			log.debug("Enrollment {} refers to a deleted student", enrollment.getIdEnrollment());
		} catch (DependencyUnavailableException e) {
			degraded = true;
		}
		try {
			course = courseClient.getCourse(enrollment.getCourseId());
		} catch (CourseNotFoundException e) {
			log.debug("Enrollment {} refers to a deleted course", enrollment.getIdEnrollment());
		} catch (DependencyUnavailableException e) {
			degraded = true;
		}
		return new Related(student, course, degraded);
	}

	private static <T> Lookup<T> lookup(Supplier<List<T>> call, Function<T, Long> id) {
		try {
			return new Lookup<>(call.get().stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a)),
					false);
		} catch (DependencyUnavailableException e) {
			return new Lookup<>(Map.of(), true);
		}
	}

	private record Lookup<T>(Map<Long, T> byId, boolean unavailable) {}

	private record Related(StudentSummary student, CourseSummary course, boolean degraded) {}
}
