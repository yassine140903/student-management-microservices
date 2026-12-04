import { Injectable } from '@angular/core';
import { CrudService } from '../api/crud.service';
import { Course, CoursePayload } from '../models/course.model';

@Injectable({ providedIn: 'root' })
export class CourseService extends CrudService<Course, CoursePayload> {
  constructor() {
    super('courses');
  }
}
