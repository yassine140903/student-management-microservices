package tn.fst.sms.department.mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import tn.fst.sms.department.dto.DepartmentRequest;
import tn.fst.sms.department.dto.DepartmentResponse;
import tn.fst.sms.department.entities.Department;

/** Ported from the monolith's DepartmentMapperTest. */
class DepartmentMapperTest {

	@Test
	void mapsBothWaysAndHandlesNull() {
		Department entity = DepartmentMapper.toEntity(new DepartmentRequest(" CS ", "A", "123", "Dr A"));
		assertNull(entity.getIdDepartment());
		assertEquals("CS", entity.getName());
		assertEquals("A", entity.getLocation());
		assertEquals("123", entity.getPhone());
		assertEquals("Dr A", entity.getHead());

		entity.setIdDepartment(3L);
		assertEquals(new DepartmentResponse(3L, "CS", "A", "123", "Dr A"), DepartmentMapper.toResponse(entity));
		assertNull(DepartmentMapper.toResponse(null));
		assertNull(DepartmentMapper.toEntity(null));
	}
}
