package tn.fst.sms.student.repositories;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.fst.sms.student.entities.Student;

public interface StudentRepository extends JpaRepository<Student, Long> {

	List<Student> findByDepartmentIdDepartment(Long idDepartment, Sort sort);

	long countByDepartmentIdDepartment(Long idDepartment);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCaseAndIdStudentNot(String email, Long idStudent);
}
