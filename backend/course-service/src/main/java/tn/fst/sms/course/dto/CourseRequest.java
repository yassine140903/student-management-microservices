package tn.fst.sms.course.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /courses} and {@code PUT /courses/{id}}. */
public record CourseRequest(
		@NotBlank @Size(max = 100) String name,
		@NotBlank @Pattern(regexp = "\\s*[A-Za-z0-9-]{2,20}\\s*", message = "2 to 20 letters, digits or dashes") String code,
		@Min(1) @Max(20) int credit,
		@Size(max = 1000) String description) {
}
