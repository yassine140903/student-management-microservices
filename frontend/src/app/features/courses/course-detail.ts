import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Course } from '../../core/models/course.model';
import { Enrollment } from '../../core/models/enrollment.model';
import { CourseService } from '../../core/services/course.service';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { AsyncState } from '../../shared/components/async-state';
import { TableColumn } from '../../shared/components/data-table';
import { EntityDetail } from '../../shared/components/entity-detail';
import { PageHeader } from '../../shared/components/page-header';
import { EnrollmentsSection } from '../enrollments/enrollments-section';

@Component({
  selector: 'app-course-detail',
  imports: [PageHeader, AsyncState, EnrollmentsSection, MatButton, MatIcon, RouterLink],
  template: `
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as course) {
        <app-page-header [title]="course.code + ' · ' + course.name" backLink="/courses">
          <a mat-stroked-button routerLink="edit"><mat-icon>edit</mat-icon> Edit</a>
          <button mat-flat-button class="danger" type="button" (click)="remove(course)">
            <mat-icon>delete</mat-icon> Delete
          </button>
        </app-page-header>
        <dl class="details">
          <dt>ID</dt>
          <dd>{{ course.idCourse }}</dd>
          <dt>Code</dt>
          <dd>{{ course.code }}</dd>
          <dt>Credits</dt>
          <dd>{{ course.credit }}</dd>
          <dt>Description</dt>
          <dd>{{ course.description ?? '—' }}</dd>
        </dl>
        <app-enrollments-section
          title="Enrolled students"
          hint="Served by enrollment-service, which calls student-service for the names."
          emptyMessage="No student is enrolled in this course."
          [state]="related()"
          [columns]="enrollmentColumns"
          (retry)="reload()"
        />
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class CourseDetail extends EntityDetail<Course, Enrollment[]> {
  private readonly api = inject(CourseService);
  private readonly enrollmentService = inject(EnrollmentService);

  protected readonly enrollmentColumns: TableColumn<Enrollment>[] = [
    { key: 'student', header: 'Student', value: (e) => e.studentName ?? `#${e.studentId}` },
    { key: 'date', header: 'Date', value: (e) => e.enrollmentDate, type: 'date' },
    { key: 'status', header: 'Status', value: (e) => e.status },
    { key: 'grade', header: 'Grade', value: (e) => e.grade, type: 'amount' },
  ];

  protected fetch(id: number): Observable<Course> {
    return this.api.get(id);
  }

  protected fetchRelated(id: number): Observable<Enrollment[]> {
    return this.enrollmentService.listByCourse(id);
  }

  protected remove(course: Course): void {
    this.removeAndLeave(
      { title: 'Delete course', message: `Delete course ${course.code} "${course.name}"?` },
      () => this.api.delete(course.idCourse),
      'Course deleted',
      '/courses',
    );
  }
}
