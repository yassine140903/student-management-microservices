/** `DepartmentResponse` (student-service) */
export interface Department {
  idDepartment: number;
  name: string;
  location: string | null;
  phone: string | null;
  head: string | null;
}

/** `DepartmentRequest` */
export interface DepartmentPayload {
  name: string;
  location: string | null;
  phone: string | null;
  head: string | null;
}
