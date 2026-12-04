package tn.fst.sms.config;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;
import tn.fst.sms.enrollment.repositories.EnrollmentRepository;
import tn.fst.sms.integration.CourseSummary;
import tn.fst.sms.integration.ResilientCourseClient;
import tn.fst.sms.integration.ResilientStudentClient;
import tn.fst.sms.integration.StudentSummary;
import tn.fst.sms.web.DependencyUnavailableException;

/**
 * Demo data (profile {@code dev}, {@code app.seed.enabled=true}). Seeds name students by email and courses
 * by code; their ids are read from student-service and course-service through Feign. Those services seed
 * their own data while starting, so this waits (up to about a minute) until every reference is known; after
 * that it logs a warning and the service starts without the sample enrollments. It runs only on an empty
 * table, and an enrollment with the same student, course and date is never saved twice.
 */
@Component
@Profile("dev")
@Slf4j
public class EnrollmentDataSeeder implements ApplicationRunner {

	private static final int ATTEMPTS = 20;

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final EnrollmentRepository enrollmentRepository;
	private final ResilientStudentClient studentClient;
	private final ResilientCourseClient courseClient;
	private final boolean enabled;
	private final long waitMs;

	public EnrollmentDataSeeder(EnrollmentRepository enrollmentRepository, ResilientStudentClient studentClient,
			ResilientCourseClient courseClient, @Value("${app.seed.enabled:false}") boolean enabled,
			@Value("${app.seed.wait-ms:3000}") long waitMs) {
		this.enrollmentRepository = enrollmentRepository;
		this.studentClient = studentClient;
		this.courseClient = courseClient;
		this.enabled = enabled;
		this.waitMs = waitMs;
	}

	@Override
	public void run(ApplicationArguments args) throws IOException, InterruptedException {
		if (!enabled) {
			return;
		}
		if (enrollmentRepository.count() > 0) {
			// Already seeded. Checking the references again could fail for good once a seeded
			// student or course has been deleted, and must not block the service.
			log.info("Enrollment seed skipped: enrollments already exist");
			return;
		}
		List<EnrollmentSeed> seeds = read();
		for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
			try {
				List<Enrollment> enrollments = resolve(seeds, index(studentClient.getStudents(), StudentSummary::email),
						index(courseClient.getCourses(), CourseSummary::code));
				int created = 0;
				for (Enrollment enrollment : enrollments) {
					if (!enrollmentRepository.existsByStudentIdAndCourseIdAndEnrollmentDate(enrollment.getStudentId(),
							enrollment.getCourseId(), enrollment.getEnrollmentDate())) {
						enrollmentRepository.save(enrollment);
						created++;
					}
				}
				log.info("Enrollment seed: {} enrollment(s) created", created);
				return;
			} catch (DependencyUnavailableException | IllegalStateException e) {
				log.info("Enrollment seed waiting for student-service and course-service ({}/{}): {}", attempt,
						ATTEMPTS, e.getMessage());
				Thread.sleep(waitMs);
			}
		}
		// Demo data only: the service still starts, without the sample enrollments.
		log.warn("Enrollment seed gave up after {} attempts: students or courses still missing", ATTEMPTS);
	}

	/** Turns the seeds into enrollments; throws if a student email or course code is not known (yet). */
	static List<Enrollment> resolve(List<EnrollmentSeed> seeds, Map<String, StudentSummary> studentsByEmail,
			Map<String, CourseSummary> coursesByCode) {
		List<Enrollment> enrollments = new ArrayList<>();
		for (EnrollmentSeed seed : seeds) {
			StudentSummary student = studentsByEmail.get(seed.studentEmail());
			CourseSummary course = coursesByCode.get(seed.courseCode());
			if (student == null || course == null) {
				throw new IllegalStateException("not found yet: " + (student == null ? seed.studentEmail() : seed.courseCode()));
			}
			enrollments.add(new Enrollment(null, LocalDate.parse(seed.date()), seed.grade(), seed.status(),
					student.idStudent(), course.idCourse()));
		}
		return enrollments;
	}

	private static <T> Map<String, T> index(List<T> items, Function<T, String> key) {
		return items.stream().collect(Collectors.toMap(key, Function.identity(), (first, duplicate) -> first));
	}

	private List<EnrollmentSeed> read() throws IOException {
		try (InputStream input = new ClassPathResource("seed/enrollments.json").getInputStream()) {
			return objectMapper.readValue(input, new TypeReference<List<EnrollmentSeed>>() {});
		}
	}

	record EnrollmentSeed(String studentEmail, String courseCode, String date, Double grade, Status status) {}
}
