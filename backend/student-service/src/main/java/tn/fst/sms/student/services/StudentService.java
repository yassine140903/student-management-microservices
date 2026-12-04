package tn.fst.sms.student.services;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.fst.sms.student.entities.Student;
import tn.fst.sms.student.exceptions.DuplicateEmailException;
import tn.fst.sms.student.exceptions.StudentNotFoundException;
import tn.fst.sms.student.repositories.StudentRepository;

@Service
@Slf4j
@Transactional
public class StudentService implements IStudentService {

	private static final Sort BY_NAME = Sort.by("lastName", "firstName");

	private final StudentRepository studentRepository;

	public StudentService(StudentRepository studentRepository) {
		this.studentRepository = studentRepository;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Student> getAllStudents() {
		List<Student> students = studentRepository.findAll(BY_NAME);
		log.debug("Found {} students", students.size());
		return students;
	}

	@Override
	@Transactional(readOnly = true)
	public List<Student> getStudentsByDepartment(Long idDepartment) {
		return studentRepository.findByDepartmentIdDepartment(idDepartment, BY_NAME);
	}

	@Override
	@Transactional(readOnly = true)
	public Student getStudentById(Long idStudent) {
		return studentRepository.findById(idStudent).orElseThrow(() -> new StudentNotFoundException(idStudent));
	}

	@Override
	public Student createStudent(Student student) {
		if (studentRepository.existsByEmailIgnoreCase(student.getEmail())) {
			throw new DuplicateEmailException(student.getEmail());
		}
		student.setIdStudent(null);
		Student saved = studentRepository.save(student);
		log.info("Created student {}", saved.getIdStudent());
		return saved;
	}

	@Override
	public Student updateStudent(Student student) {
		if (studentRepository.existsByEmailIgnoreCaseAndIdStudentNot(student.getEmail(), student.getIdStudent())) {
			throw new DuplicateEmailException(student.getEmail());
		}
		return studentRepository.save(student);
	}

	@Override
	public void deleteStudent(Long idStudent) {
		if (!studentRepository.existsById(idStudent)) {
			throw new StudentNotFoundException(idStudent);
		}
		studentRepository.deleteById(idStudent);
		log.info("Deleted student {}", idStudent);
	}
}
