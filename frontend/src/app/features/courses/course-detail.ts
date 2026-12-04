import { ChangeDetectionStrategy, Component, DestroyRef, inject, input } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, combineLatest, switchMap } from 'rxjs';
import { LOADING, loadState } from '../../core/api/load-state';
import { Course } from '../../core/models/course.model';
import { Enrollment } from '../../core/models/enrollment.model';
import { CourseService } from '../../core/services/course.service';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { AsyncState } from '../../shared/components/async-state';
import { DataTable, TableColumn } from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

@Component({
  selector: 'app-course-detail',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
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
        <section class="section">
          <h2 class="form-section-title">Enrolled students</h2>
          <p class="hint">
            Served by enrollment-service, which calls student-service for the names.
          </p>
          <app-async-state [state]="enrollments()" (retry)="reload()">
            @if (enrollments().data; as rows) {
              @if (rows.length) {
                <app-data-table
                  [rows]="rows"
                  [columns]="enrollmentColumns"
                  (rowClick)="openEnrollment($event)"
                />
              } @else {
                <app-empty-state message="No student is enrolled in this course." />
              }
            }
          </app-async-state>
        </section>
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class CourseDetail {
  private readonly api = inject(CourseService);
  private readonly enrollmentService = inject(EnrollmentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  readonly id = input.required<string>();

  private readonly id$ = combineLatest([toObservable(this.id), this.reload$]);

  protected readonly state = toSignal(
    this.id$.pipe(switchMap(([id]) => loadState(this.api.get(Number(id))))),
    { initialValue: LOADING },
  );

  protected readonly enrollments = toSignal(
    this.id$.pipe(switchMap(([id]) => loadState(this.enrollmentService.listByCourse(Number(id))))),
    { initialValue: LOADING },
  );

  protected readonly enrollmentColumns: TableColumn<Enrollment>[] = [
    { key: 'student', header: 'Student', value: (e) => e.studentName ?? `#${e.studentId}` },
    { key: 'date', header: 'Date', value: (e) => e.enrollmentDate, type: 'date' },
    { key: 'status', header: 'Status', value: (e) => e.status },
    { key: 'grade', header: 'Grade', value: (e) => e.grade, type: 'amount' },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected openEnrollment(enrollment: Enrollment): void {
    void this.router.navigate(['/enrollments', enrollment.idEnrollment]);
  }

  protected remove(course: Course): void {
    this.confirm
      .confirmAndRun(
        { title: 'Delete course', message: `Delete course ${course.code} "${course.name}"?` },
        () => this.api.delete(course.idCourse),
        'Course deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => void this.router.navigate(['/courses']));
  }
}
