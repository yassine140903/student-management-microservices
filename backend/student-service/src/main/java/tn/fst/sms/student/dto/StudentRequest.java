package tn.fst.sms.student.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /students} and {@code PUT /students/{id}}. {@code departmentId} is optional. */
public record StudentRequest(
		@NotBlank @Size(max = 100) String firstName,
		@NotBlank @Size(max = 100) String lastName,
		@NotBlank @Email @Size(max = 255) String email,
		@Size(max = 30) String phone,
		@Past LocalDate dateOfBirth,
		@Size(max = 255) String address,
		Long departmentId) {
}
