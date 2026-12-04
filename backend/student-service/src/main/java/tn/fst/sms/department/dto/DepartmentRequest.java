package tn.fst.sms.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /departments} and {@code PUT /departments/{id}}. */
public record DepartmentRequest(
		@NotBlank @Size(max = 100) String name,
		@Size(max = 255) String location,
		@Size(max = 30) String phone,
		@Size(max = 255) String head) {
}
