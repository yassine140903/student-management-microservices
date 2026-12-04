export const ENROLLMENT_STATUSES = [
  'ACTIVE',
  'COMPLETED',
  'FAILED',
  'DROPPED',
  'WITHDRAWN',
] as const;

/** `Status` enum (enrollment-service) */
export type EnrollmentStatus = (typeof ENROLLMENT_STATUSES)[number];

/**
 * `EnrollmentResponse`. `degraded` is true when student-service or course-service could not answer:
 * the enrollment is still returned, without the names.
 */
export interface Enrollment {
  idEnrollment: number;
  enrollmentDate: string;
  grade: number | null;
  status: EnrollmentStatus;
  studentId: number;
  studentName: string | null;
  courseId: number;
  courseCode: string | null;
  courseName: string | null;
  degraded: boolean;
}

/** The student as enrollment-service receives it from student-service. */
export interface StudentSummary {
  idStudent: number;
  firstName: string;
  lastName: string;
  email: string;
  departmentId: number | null;
  departmentName: string | null;
}

/** The course as enrollment-service receives it from course-service. */
export interface CourseSummary {
  idCourse: number;
  code: string;
  name: string;
  credit: number;
}

/** `EnrollmentDetailsResponse` (`GET /enrollments/{id}/details`). */
export interface EnrollmentDetails {
  idEnrollment: number;
  enrollmentDate: string;
  grade: number | null;
  status: EnrollmentStatus;
  student: StudentSummary | null;
  course: CourseSummary | null;
  degraded: boolean;
}

/** `EnrollmentRequest`. Date (default today), grade and status (default ACTIVE) are optional. */
export interface EnrollmentPayload {
  enrollmentDate: string | null;
  grade: number | null;
  status: EnrollmentStatus | null;
  studentId: number;
  courseId: number;
}
