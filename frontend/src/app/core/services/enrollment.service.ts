import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { CrudService } from '../api/crud.service';
import { Enrollment, EnrollmentDetails, EnrollmentPayload } from '../models/enrollment.model';

@Injectable({ providedIn: 'root' })
export class EnrollmentService extends CrudService<Enrollment, EnrollmentPayload> {
  constructor() {
    super('enrollments');
  }

  listByStudent(studentId: number): Observable<Enrollment[]> {
    return this.http.get<Enrollment[]>(this.baseUrl, { params: { studentId } });
  }

  listByCourse(courseId: number): Observable<Enrollment[]> {
    return this.http.get<Enrollment[]>(this.baseUrl, { params: { courseId } });
  }

  details(id: number): Observable<EnrollmentDetails> {
    return this.http.get<EnrollmentDetails>(`${this.baseUrl}/${id}/details`);
  }
}
