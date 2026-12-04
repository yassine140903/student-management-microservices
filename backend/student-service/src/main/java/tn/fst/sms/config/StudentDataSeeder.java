package tn.fst.sms.config;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;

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
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.repositories.StudentRepository;

/**
 * Demo data (profile {@code dev}, {@code app.seed.enabled=true}): departments, then students attached to
 * them by department name. Idempotent: existing names / emails are skipped. Only the first instance seeds.
 */
@Component
@Profile("dev")
@Slf4j
public class StudentDataSeeder implements ApplicationRunner {

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final DepartmentRepository departmentRepository;
	private final StudentRepository studentRepository;
	private final boolean enabled;

	public StudentDataSeeder(DepartmentRepository departmentRepository, StudentRepository studentRepository,
			@Value("${app.seed.enabled:false}") boolean enabled) {
		this.departmentRepository = departmentRepository;
		this.studentRepository = studentRepository;
		this.enabled = enabled;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		if (!enabled) {
			return;
		}
		int departments = 0;
		for (DepartmentSeed seed : read("seed/departments.json", new TypeReference<List<DepartmentSeed>>() {})) {
			if (!departmentRepository.existsByNameIgnoreCase(seed.name())) {
				departmentRepository.save(new Department(null, seed.name(), seed.location(), seed.phone(), seed.head()));
				departments++;
			}
		}
		int students = 0;
		for (StudentSeed seed : read("seed/students.json", new TypeReference<List<StudentSeed>>() {})) {
			if (studentRepository.existsByEmailIgnoreCase(seed.email())) {
				continue;
			}
			Department department = departmentRepository.findByNameIgnoreCase(seed.department())
					.orElseThrow(() -> new IllegalStateException("Seed department not found: " + seed.department()));
			studentRepository.save(new Student(null, seed.firstName(), seed.lastName(), seed.email(), seed.phone(),
					LocalDate.parse(seed.dateOfBirth()), seed.address(), department));
			students++;
		}
		log.info("Student seed: {} department(s) and {} student(s) created", departments, students);
	}

	private <T> T read(String path, TypeReference<T> type) throws IOException {
		try (InputStream input = new ClassPathResource(path).getInputStream()) {
			return objectMapper.readValue(input, type);
		}
	}

	private record DepartmentSeed(String name, String location, String phone, String head) {}

	private record StudentSeed(String firstName, String lastName, String email, String phone, String dateOfBirth,
			String address, String department) {}
}
