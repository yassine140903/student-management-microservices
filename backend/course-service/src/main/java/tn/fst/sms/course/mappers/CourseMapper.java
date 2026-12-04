package tn.fst.sms.course.mappers;

import java.util.Locale;

import tn.fst.sms.course.dto.CourseRequest;
import tn.fst.sms.course.dto.CourseResponse;
import tn.fst.sms.course.entities.Course;

public final class CourseMapper {

	private CourseMapper() {
	}

	public static Course toEntity(CourseRequest request) {
		if (request == null) {
			return null;
		}
		Course course = new Course();
		course.setName(request.name().trim());
		course.setCode(normalizeCode(request.code()));
		course.setCredit(request.credit());
		course.setDescription(request.description());
		return course;
	}

	public static CourseResponse toResponse(Course course) {
		if (course == null) {
			return null;
		}
		return new CourseResponse(course.getIdCourse(), course.getName(), course.getCode(), course.getCredit(),
				course.getDescription());
	}

	public static String normalizeCode(String code) {
		return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
	}
}
