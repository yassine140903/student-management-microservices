package tn.fst.sms.student.services;

import java.util.List;

import tn.fst.sms.student.entities.Student;

public interface IStudentService {

	List<Student> getAllStudents();

	List<Student> getStudentsByDepartment(Long idDepartment);

	Student getStudentById(Long idStudent);

	Student createStudent(Student student);

	/** Saves a student loaded with {@link #getStudentById} and then changed. */
	Student updateStudent(Student student);

	void deleteStudent(Long idStudent);
}
