import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { CrudService } from '../api/crud.service';
import { Student, StudentPayload } from '../models/student.model';

@Injectable({ providedIn: 'root' })
export class StudentService extends CrudService<Student, StudentPayload> {
  constructor() {
    super('students');
  }

  listByDepartment(departmentId: number): Observable<Student[]> {
    return this.http.get<Student[]>(this.baseUrl, { params: { departmentId } });
  }
}
