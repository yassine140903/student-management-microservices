/** `StudentResponse` (student-service). Dates are `yyyy-MM-dd`. */
export interface Student {
  idStudent: number;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  dateOfBirth: string | null;
  address: string | null;
  departmentId: number | null;
  departmentName: string | null;
}

/** `StudentRequest`. `departmentId` is optional. */
export interface StudentPayload {
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  dateOfBirth: string | null;
  address: string | null;
  departmentId: number | null;
}
