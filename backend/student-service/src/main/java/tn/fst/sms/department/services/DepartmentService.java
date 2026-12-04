package tn.fst.sms.department.services;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.department.entities.Department;
import tn.fst.sms.department.exceptions.DepartmentInUseException;
import tn.fst.sms.department.exceptions.DepartmentNotFoundException;
import tn.fst.sms.department.exceptions.DuplicateDepartmentNameException;
import tn.fst.sms.department.repositories.DepartmentRepository;
import tn.fst.sms.student.repositories.StudentRepository;

@Service
@Slf4j
@Transactional
public class DepartmentService implements IDepartmentService {

	private final DepartmentRepository departmentRepository;
	private final StudentRepository studentRepository;

	public DepartmentService(DepartmentRepository departmentRepository, StudentRepository studentRepository) {
		this.departmentRepository = departmentRepository;
		this.studentRepository = studentRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Department> getAllDepartments() {
		log.info("Fetching all departments");
		return departmentRepository.findAll(Sort.by("name"));
	}

	@Override
	@Transactional(readOnly = true)
	public Department getDepartmentById(Long idDepartment) {
		return departmentRepository.findById(idDepartment)
				.orElseThrow(() -> new DepartmentNotFoundException(idDepartment));
	}

	@Override
	public Department createDepartment(Department department) {
		if (departmentRepository.existsByNameIgnoreCase(department.getName())) {
			throw new DuplicateDepartmentNameException(department.getName());
		}
		department.setIdDepartment(null);
		Department saved = departmentRepository.save(department);
		log.info("Created department {} ({})", saved.getIdDepartment(), saved.getName());
		return saved;
	}

	@Override
	public Department updateDepartment(Long idDepartment, Department changes) {
		Department department = getDepartmentById(idDepartment);
		if (departmentRepository.existsByNameIgnoreCaseAndIdDepartmentNot(changes.getName(), idDepartment)) {
			throw new DuplicateDepartmentNameException(changes.getName());
		}
		department.setName(changes.getName());
		department.setLocation(changes.getLocation());
		department.setPhone(changes.getPhone());
		department.setHead(changes.getHead());
		return departmentRepository.save(department);
	}

	/** A department that still has students cannot be deleted (409): their department id would dangle. */
	@Override
	public void deleteDepartment(Long idDepartment) {
		if (!departmentRepository.existsById(idDepartment)) {
			throw new DepartmentNotFoundException(idDepartment);
		}
		long students = studentRepository.countByDepartmentIdDepartment(idDepartment);
		if (students > 0) {
			throw new DepartmentInUseException(idDepartment, students);
		}
		departmentRepository.deleteById(idDepartment);
		log.info("Deleted department {}", idDepartment);
	}
}
