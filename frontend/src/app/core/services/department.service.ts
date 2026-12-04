import { Injectable } from '@angular/core';
import { CrudService } from '../api/crud.service';
import { Department, DepartmentPayload } from '../models/department.model';

@Injectable({ providedIn: 'root' })
export class DepartmentService extends CrudService<Department, DepartmentPayload> {
  constructor() {
    super('departments');
  }
}
