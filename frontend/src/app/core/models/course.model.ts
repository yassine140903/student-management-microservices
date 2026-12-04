/** `CourseResponse` (course-service) */
export interface Course {
  idCourse: number;
  name: string;
  code: string;
  credit: number;
  description: string | null;
}

/** `CourseRequest`. The backend trims the code and stores it in upper case. */
export interface CoursePayload {
  name: string;
  code: string;
  credit: number;
  description: string | null;
}
