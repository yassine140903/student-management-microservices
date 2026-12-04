package tn.fst.sms.course.mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import tn.fst.sms.course.dto.CourseRequest;
import tn.fst.sms.course.dto.CourseResponse;
import tn.fst.sms.course.entities.Course;

class CourseMapperTest {

	@Test
	void mapsBothWaysAndHandlesNull() {
		Course entity = CourseMapper.toEntity(new CourseRequest(" Big Data ", " gl505 ", 3, "Hadoop, Spark"));

		assertNull(entity.getIdCourse());
		assertEquals("Big Data", entity.getName());
		assertEquals("GL505", entity.getCode());
		assertEquals(3, entity.getCredit());
		assertEquals("Hadoop, Spark", entity.getDescription());

		entity.setIdCourse(8L);
		CourseResponse response = CourseMapper.toResponse(entity);
		assertEquals(new CourseResponse(8L, "Big Data", "GL505", 3, "Hadoop, Spark"), response);
		assertNull(CourseMapper.toEntity(null));
		assertNull(CourseMapper.toResponse(null));
	}
}
