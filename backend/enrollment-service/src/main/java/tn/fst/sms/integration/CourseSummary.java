package tn.fst.sms.integration;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The part of course-service's {@code CourseResponse} that enrollment-service uses. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CourseSummary(Long idCourse, String code, String name, int credit) {
}
