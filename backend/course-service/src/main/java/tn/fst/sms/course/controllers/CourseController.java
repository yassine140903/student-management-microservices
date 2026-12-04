package tn.fst.sms.course.controllers;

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
import org.springframework.web.bind.annotation.RestController;
import tn.fst.sms.course.dto.CourseRequest;
import tn.fst.sms.course.dto.CourseResponse;
import tn.fst.sms.course.mappers.CourseMapper;
import tn.fst.sms.course.services.ICourseService;

@RestController
@RequestMapping("/courses")
@Tag(name = "Courses", description = "Course catalogue (CRUD, JPA)")
public class CourseController {

	private final ICourseService courseService;

	public CourseController(ICourseService courseService) {
		this.courseService = courseService;
	}

	@GetMapping
	@Operation(summary = "List all courses, ordered by code")
	public List<CourseResponse> getAll() {
		return courseService.getAllCourses().stream().map(CourseMapper::toResponse).toList();
	}

	@GetMapping("/{id}")
	public CourseResponse getOne(@PathVariable Long id) {
		return CourseMapper.toResponse(courseService.getCourseById(id));
	}

	@PostMapping
	@Operation(summary = "Create a course (409 if the code already exists)")
	public ResponseEntity<CourseResponse> create(@Valid @RequestBody CourseRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(CourseMapper.toResponse(courseService.createCourse(CourseMapper.toEntity(request))));
	}

	@PutMapping("/{id}")
	public CourseResponse update(@PathVariable Long id, @Valid @RequestBody CourseRequest request) {
		return CourseMapper.toResponse(courseService.updateCourse(id, CourseMapper.toEntity(request)));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		courseService.deleteCourse(id);
		return ResponseEntity.noContent().build();
	}
}
