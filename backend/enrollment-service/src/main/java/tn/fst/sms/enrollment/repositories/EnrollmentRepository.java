package tn.fst.sms.enrollment.repositories;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import tn.fst.sms.enrollment.entities.Enrollment;
import tn.fst.sms.enrollment.entities.Status;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

	List<Enrollment> findByStudentId(Long studentId, Sort sort);

	List<Enrollment> findByCourseId(Long courseId, Sort sort);

	List<Enrollment> findByStudentIdAndCourseId(Long studentId, Long courseId, Sort sort);

	boolean existsByStudentIdAndCourseIdAndStatus(Long studentId, Long courseId, Status status);

	boolean existsByStudentIdAndCourseIdAndStatusAndIdEnrollmentNot(Long studentId, Long courseId, Status status,
			Long idEnrollment);

	boolean existsByStudentIdAndCourseIdAndEnrollmentDate(Long studentId, Long courseId, LocalDate enrollmentDate);
}
