package tn.fst.sms.department.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.fst.sms.department.entities.Department;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

	boolean existsByNameIgnoreCase(String name);

	boolean existsByNameIgnoreCaseAndIdDepartmentNot(String name, Long idDepartment);

	Optional<Department> findByNameIgnoreCase(String name);
}
