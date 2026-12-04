package tn.fst.sms.student.dto;

import java.time.LocalDate;

public record StudentResponse(
		Long idStudent,
		String firstName,
		String lastName,
		String email,
		String phone,
		LocalDate dateOfBirth,
		String address,
		Long departmentId,
		String departmentName) {
}
