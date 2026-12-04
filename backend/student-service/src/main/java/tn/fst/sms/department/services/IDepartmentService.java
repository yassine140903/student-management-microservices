package tn.fst.sms.department.services;

import java.util.List;

import tn.fst.sms.department.entities.Department;

public interface IDepartmentService {

	List<Department> getAllDepartments();

	Department getDepartmentById(Long idDepartment);

	Department createDepartment(Department department);

	Department updateDepartment(Long idDepartment, Department changes);

	void deleteDepartment(Long idDepartment);
}
