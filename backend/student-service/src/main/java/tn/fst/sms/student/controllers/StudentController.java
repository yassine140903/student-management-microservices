package tn.fst.sms.student.controllers;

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
import tn.fst.sms.student.dto.StudentRequest;
import tn.fst.sms.student.dto.StudentResponse;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.mappers.StudentMapper;
import tn.fst.sms.student.services.IStudentService;

@RestController
@RequestMapping("/students")
@Tag(name = "Students")
public class StudentController {

	private final IStudentService studentService;
	private final StudentMapper studentMapper;

	public StudentController(IStudentService studentService, StudentMapper studentMapper) {
		this.studentService = studentService;
		this.studentMapper = studentMapper;
	}

	@GetMapping
	@Operation(summary = "List students, optionally only those of one department")
	public List<StudentResponse> getAll(@RequestParam(required = false) Long departmentId) {
		List<Student> students = departmentId == null
				? studentService.getAllStudents()
				: studentService.getStudentsByDepartment(departmentId);
		return students.stream().map(studentMapper::toResponse).toList();
	}

	@GetMapping("/{id}")
	public StudentResponse getOne(@PathVariable Long id) {
		return studentMapper.toResponse(studentService.getStudentById(id));
	}

	@PostMapping
	@Operation(summary = "Create a student (409 if the email exists, 400 if the department does not)")
	public ResponseEntity<StudentResponse> create(@Valid @RequestBody StudentRequest request) {
		Student student = new Student();
		studentMapper.applyToEntity(request, student);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(studentMapper.toResponse(studentService.createStudent(student)));
	}

	@PutMapping("/{id}")
	public StudentResponse update(@PathVariable Long id, @Valid @RequestBody StudentRequest request) {
		Student student = studentService.getStudentById(id);
		studentMapper.applyToEntity(request, student);
		return studentMapper.toResponse(studentService.updateStudent(student));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		studentService.deleteStudent(id);
		return ResponseEntity.noContent().build();
	}
}
