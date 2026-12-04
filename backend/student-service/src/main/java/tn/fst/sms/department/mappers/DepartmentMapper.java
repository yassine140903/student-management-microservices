package tn.fst.sms.department.mappers;

import tn.fst.sms.department.dto.DepartmentRequest;
import tn.fst.sms.department.dto.DepartmentResponse;
import tn.fst.sms.department.entities.Department;

public final class DepartmentMapper {

	private DepartmentMapper() {
	}

	public static DepartmentResponse toResponse(Department department) {
		if (department == null) {
			return null;
		}
		return new DepartmentResponse(department.getIdDepartment(), department.getName(), department.getLocation(),
				department.getPhone(), department.getHead());
	}

	public static Department toEntity(DepartmentRequest request) {
		if (request == null) {
			return null;
		}
		Department department = new Department();
		department.setName(request.name().trim());
		department.setLocation(request.location());
		department.setPhone(request.phone());
		department.setHead(request.head());
		return department;
	}
}
