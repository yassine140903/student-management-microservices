package tn.fst.sms.cqrs.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /cqrs/courses} and {@code PUT /cqrs/courses/{id}}. */
public record CourseCommandRequest(
		@NotBlank @Size(max = 20) String code,
		@NotBlank @Size(max = 100) String name,
		@Min(1) @Max(20) int credit,
		@Size(max = 1000) String description) {
}
