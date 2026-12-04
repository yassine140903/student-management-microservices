import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, switchMap } from 'rxjs';
import { loadState } from '../../core/api/load-state';
import { ENROLLMENT_STATUSES, Enrollment } from '../../core/models/enrollment.model';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { AsyncState } from '../../shared/components/async-state';
import {
  DataTable,
  TableAction,
  TableColumn,
  TableFilter,
} from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

/** Distinct `{value, label}` options, sorted by label. */
function optionsOf(
  rows: readonly Enrollment[],
  pick: (e: Enrollment) => { value: string; label: string },
): { value: string; label: string }[] {
  const byValue = new Map(rows.map((row) => [pick(row).value, pick(row)]));
  return [...byValue.values()].sort((a, b) => a.label.localeCompare(b.label));
}

@Component({
  selector: 'app-enrollment-list',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
  template: `
    <app-page-header title="Enrollments">
      <a mat-flat-button routerLink="new"><mat-icon>add</mat-icon> New enrollment</a>
    </app-page-header>
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as enrollments) {
        @if (degraded()) {
          <p class="degraded" role="status">
            <mat-icon>cloud_off</mat-icon>
            Student or course names are temporarily unavailable (student-service or course-service
            did not answer). The enrollments are complete; the names come back when the service
            recovers.
          </p>
        }
        @if (enrollments.length) {
          <app-data-table
            [rows]="enrollments"
            [columns]="columns"
            [filters]="filters()"
            [actions]="actions"
            (rowClick)="open($event)"
          />
        } @else {
          <app-empty-state message="No enrollments yet." />
        }
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class EnrollmentList {
  private readonly api = inject(EnrollmentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  protected readonly state = toSignal(
    this.reload$.pipe(switchMap(() => loadState(this.api.list()))),
    { requireSync: true },
  );

  protected readonly degraded = computed(() =>
    (this.state().data ?? []).some((enrollment) => enrollment.degraded),
  );

  protected readonly columns: TableColumn<Enrollment>[] = [
    { key: 'id', header: 'ID', value: (e) => e.idEnrollment },
    { key: 'date', header: 'Date', value: (e) => e.enrollmentDate, type: 'date' },
    { key: 'student', header: 'Student', value: (e) => e.studentName ?? `#${e.studentId}` },
    { key: 'course', header: 'Course', value: (e) => e.courseCode ?? `#${e.courseId}` },
    { key: 'courseName', header: 'Title', value: (e) => e.courseName },
    { key: 'status', header: 'Status', value: (e) => e.status },
    { key: 'grade', header: 'Grade', value: (e) => e.grade, type: 'amount' },
  ];

  protected readonly filters = computed((): TableFilter<Enrollment>[] => {
    const rows = this.state().data ?? [];
    return [
      {
        key: 'status',
        label: 'Status',
        options: ENROLLMENT_STATUSES.map((status) => ({ value: status, label: status })),
        matches: (e, value) => e.status === value,
      },
      {
        key: 'student',
        label: 'Student',
        options: optionsOf(rows, (e) => ({
          value: String(e.studentId),
          label: e.studentName ?? `#${e.studentId}`,
        })),
        matches: (e, value) => String(e.studentId) === value,
      },
      {
        key: 'course',
        label: 'Course',
        options: optionsOf(rows, (e) => ({
          value: String(e.courseId),
          label: e.courseCode ?? `#${e.courseId}`,
        })),
        matches: (e, value) => String(e.courseId) === value,
      },
    ];
  });

  protected readonly actions: TableAction<Enrollment>[] = [
    {
      icon: 'edit',
      label: 'Edit',
      run: (e) => void this.router.navigate(['/enrollments', e.idEnrollment, 'edit']),
    },
    { icon: 'delete', label: 'Delete', warn: true, run: (e) => this.remove(e) },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected open(enrollment: Enrollment): void {
    void this.router.navigate(['/enrollments', enrollment.idEnrollment]);
  }

  private remove(enrollment: Enrollment): void {
    this.confirm
      .confirmAndRun(
        { title: 'Delete enrollment', message: `Delete enrollment #${enrollment.idEnrollment}?` },
        () => this.api.delete(enrollment.idEnrollment),
        'Enrollment deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.reload());
  }
}
