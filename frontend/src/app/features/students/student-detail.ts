import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, input } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, combineLatest, switchMap } from 'rxjs';
import { LOADING, loadState } from '../../core/api/load-state';
import { Enrollment } from '../../core/models/enrollment.model';
import { Student } from '../../core/models/student.model';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { StudentService } from '../../core/services/student.service';
import { AsyncState } from '../../shared/components/async-state';
import { DataTable, TableColumn } from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

@Component({
  selector: 'app-student-detail',
  imports: [
    DatePipe,
    PageHeader,
    AsyncState,
    DataTable,
    EmptyState,
    MatButton,
    MatIcon,
    RouterLink,
  ],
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
        <section class="section">
          <h2 class="form-section-title">Enrollments</h2>
          <p class="hint">
            Served by enrollment-service, which calls course-service for the names.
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
                <app-empty-state message="This student has no enrollments." />
              }
            }
          </app-async-state>
        </section>
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class StudentDetail {
  private readonly api = inject(StudentService);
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

  /** Loaded on its own, so the student still shows when enrollment-service is down. */
  protected readonly enrollments = toSignal(
    this.id$.pipe(switchMap(([id]) => loadState(this.enrollmentService.listByStudent(Number(id))))),
    { initialValue: LOADING },
  );

  protected readonly enrollmentColumns: TableColumn<Enrollment>[] = [
    { key: 'date', header: 'Date', value: (e) => e.enrollmentDate, type: 'date' },
    { key: 'code', header: 'Course', value: (e) => e.courseCode ?? `#${e.courseId}` },
    { key: 'name', header: 'Title', value: (e) => e.courseName },
    { key: 'status', header: 'Status', value: (e) => e.status },
    { key: 'grade', header: 'Grade', value: (e) => e.grade, type: 'amount' },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected openEnrollment(enrollment: Enrollment): void {
    void this.router.navigate(['/enrollments', enrollment.idEnrollment]);
  }

  protected remove(student: Student): void {
    this.confirm
      .confirmAndRun(
        {
          title: 'Delete student',
          message: `Delete student ${student.firstName} ${student.lastName}?`,
        },
        () => this.api.delete(student.idStudent),
        'Student deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => void this.router.navigate(['/students']));
  }
}
