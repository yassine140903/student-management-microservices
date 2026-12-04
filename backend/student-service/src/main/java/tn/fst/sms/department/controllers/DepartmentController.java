package tn.fst.sms.department.controllers;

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
import tn.fst.sms.department.dto.DepartmentRequest;
import tn.fst.sms.department.dto.DepartmentResponse;
import tn.fst.sms.department.mappers.DepartmentMapper;
import tn.fst.sms.department.services.IDepartmentService;

@RestController
@RequestMapping("/departments")
@Tag(name = "Departments")
public class DepartmentController {

	private final IDepartmentService departmentService;

	public DepartmentController(IDepartmentService departmentService) {
		this.departmentService = departmentService;
	}

	@GetMapping
	public List<DepartmentResponse> getAll() {
		return departmentService.getAllDepartments().stream().map(DepartmentMapper::toResponse).toList();
	}

	@GetMapping("/{id}")
	public DepartmentResponse getOne(@PathVariable Long id) {
		return DepartmentMapper.toResponse(departmentService.getDepartmentById(id));
	}

	@PostMapping
	@Operation(summary = "Create a department (409 if the name already exists)")
	public ResponseEntity<DepartmentResponse> create(@Valid @RequestBody DepartmentRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(
				DepartmentMapper.toResponse(departmentService.createDepartment(DepartmentMapper.toEntity(request))));
	}

	@PutMapping("/{id}")
	public DepartmentResponse update(@PathVariable Long id, @Valid @RequestBody DepartmentRequest request) {
		return DepartmentMapper.toResponse(departmentService.updateDepartment(id, DepartmentMapper.toEntity(request)));
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Delete a department (409 while it still has students)")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		departmentService.deleteDepartment(id);
		return ResponseEntity.noContent().build();
	}
}
