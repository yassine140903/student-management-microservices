import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Enrollment } from '../../core/models/enrollment.model';
import { Student } from '../../core/models/student.model';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { StudentService } from '../../core/services/student.service';
import { AsyncState } from '../../shared/components/async-state';
import { TableColumn } from '../../shared/components/data-table';
import { EntityDetail } from '../../shared/components/entity-detail';
import { PageHeader } from '../../shared/components/page-header';
import { EnrollmentsSection } from '../enrollments/enrollments-section';

@Component({
  selector: 'app-student-detail',
  imports: [DatePipe, PageHeader, AsyncState, EnrollmentsSection, MatButton, MatIcon, RouterLink],
  template: `
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as student) {
        <app-page-header [title]="student.firstName + ' ' + student.lastName" backLink="/students">
          <a mat-stroked-button routerLink="edit"><mat-icon>edit</mat-icon> Edit</a>
          <button mat-flat-button class="danger" type="button" (click)="remove(student)">
            <mat-icon>delete</mat-icon> Delete
          </button>
        </app-page-header>
        <dl class="details">
          <dt>ID</dt>
          <dd>{{ student.idStudent }}</dd>
          <dt>Email</dt>
          <dd>{{ student.email }}</dd>
          <dt>Phone</dt>
          <dd>{{ student.phone ?? '—' }}</dd>
          <dt>Date of birth</dt>
          <dd>{{ (student.dateOfBirth | date: 'mediumDate') ?? '—' }}</dd>
          <dt>Address</dt>
          <dd>{{ student.address ?? '—' }}</dd>
          <dt>Department</dt>
          <dd>
            @if (student.departmentId) {
              <a [routerLink]="['/departments', student.departmentId]">
                {{ student.departmentName }}
              </a>
            } @else {
              —
            }
          </dd>
        </dl>
        <!-- Loaded on its own, so the student still shows when enrollment-service is down. -->
        <app-enrollments-section
          title="Enrollments"
          hint="Served by enrollment-service, which calls course-service for the names."
          emptyMessage="This student has no enrollments."
          [state]="related()"
          [columns]="enrollmentColumns"
          (retry)="reload()"
        />
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class StudentDetail extends EntityDetail<Student, Enrollment[]> {
  private readonly api = inject(StudentService);
  private readonly enrollmentService = inject(EnrollmentService);

  protected readonly enrollmentColumns: TableColumn<Enrollment>[] = [
    { key: 'date', header: 'Date', value: (e) => e.enrollmentDate, type: 'date' },
    { key: 'code', header: 'Course', value: (e) => e.courseCode ?? `#${e.courseId}` },
    { key: 'name', header: 'Title', value: (e) => e.courseName },
    { key: 'status', header: 'Status', value: (e) => e.status },
    { key: 'grade', header: 'Grade', value: (e) => e.grade, type: 'amount' },
  ];

  protected fetch(id: number): Observable<Student> {
    return this.api.get(id);
  }

  protected fetchRelated(id: number): Observable<Enrollment[]> {
    return this.enrollmentService.listByStudent(id);
  }

  protected remove(student: Student): void {
    this.removeAndLeave(
      {
        title: 'Delete student',
        message: `Delete student ${student.firstName} ${student.lastName}?`,
      },
      () => this.api.delete(student.idStudent),
      'Student deleted',
      '/students',
    );
  }
}
