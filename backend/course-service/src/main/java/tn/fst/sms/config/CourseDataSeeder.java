package tn.fst.sms.config;

import java.io.IOException;
import java.io.InputStream;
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
import tn.fst.sms.course.entities.Course;
import tn.fst.sms.course.repositories.CourseRepository;

/** Demo data (profile {@code dev}, {@code app.seed.enabled=true}). Idempotent: an existing code is skipped. */
@Component
@Profile("dev")
@Slf4j
public class CourseDataSeeder implements ApplicationRunner {

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final CourseRepository courseRepository;
	private final boolean enabled;

	public CourseDataSeeder(CourseRepository courseRepository, @Value("${app.seed.enabled:false}") boolean enabled) {
		this.courseRepository = courseRepository;
		this.enabled = enabled;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		if (!enabled) {
			return;
		}
		int created = 0;
		for (CourseSeed seed : read()) {
			if (!courseRepository.existsByCodeIgnoreCase(seed.code())) {
				courseRepository.save(new Course(null, seed.name(), seed.code(), seed.credit(), seed.description()));
				created++;
			}
		}
		log.info("Course seed: {} course(s) created", created);
	}

	private List<CourseSeed> read() throws IOException {
		try (InputStream input = new ClassPathResource("seed/courses.json").getInputStream()) {
			return objectMapper.readValue(input, new TypeReference<List<CourseSeed>>() {});
		}
	}

	private record CourseSeed(String code, String name, int credit, String description) {}
}
