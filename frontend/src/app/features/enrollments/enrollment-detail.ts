import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, input } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, combineLatest, switchMap } from 'rxjs';
import { LOADING, loadState } from '../../core/api/load-state';
import { EnrollmentDetails } from '../../core/models/enrollment.model';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

@Component({
  selector: 'app-enrollment-detail',
  imports: [DatePipe, DecimalPipe, PageHeader, AsyncState, MatButton, MatIcon, RouterLink],
  template: `
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as enrollment) {
        <app-page-header [title]="'Enrollment #' + enrollment.idEnrollment" backLink="/enrollments">
          <a mat-stroked-button routerLink="edit"><mat-icon>edit</mat-icon> Edit</a>
          <button mat-flat-button class="danger" type="button" (click)="remove(enrollment)">
            <mat-icon>delete</mat-icon> Delete
          </button>
        </app-page-header>

        @if (enrollment.degraded) {
          <p class="degraded" role="status">
            <mat-icon>cloud_off</mat-icon>
            Part of this page is temporarily unavailable (student-service or course-service did not
            answer). The enrollment data below is complete.
          </p>
        }

        <dl class="details">
          <dt>Date</dt>
          <dd>{{ enrollment.enrollmentDate | date: 'mediumDate' }}</dd>
          <dt>Status</dt>
          <dd>{{ enrollment.status }}</dd>
          <dt>Grade</dt>
          <dd>{{ enrollment.grade === null ? '—' : (enrollment.grade | number: '1.2-2') }}</dd>
        </dl>

        <section class="section">
          <h2 class="form-section-title">Student (from student-service)</h2>
          @if (enrollment.student; as student) {
            <dl class="details">
              <dt>Name</dt>
              <dd>
                <a [routerLink]="['/students', student.idStudent]">
                  {{ student.firstName }} {{ student.lastName }}
                </a>
              </dd>
              <dt>Email</dt>
              <dd>{{ student.email }}</dd>
              <dt>Department</dt>
              <dd>{{ student.departmentName ?? '—' }}</dd>
            </dl>
          } @else {
            <p class="hint">Not available.</p>
          }
        </section>

        <section class="section">
          <h2 class="form-section-title">Course (from course-service)</h2>
          @if (enrollment.course; as course) {
            <dl class="details">
              <dt>Course</dt>
              <dd>
                <a [routerLink]="['/courses', course.idCourse]">
                  {{ course.code }} · {{ course.name }}
                </a>
              </dd>
              <dt>Credits</dt>
              <dd>{{ course.credit }}</dd>
            </dl>
          } @else {
            <p class="hint">Not available.</p>
          }
        </section>
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class EnrollmentDetail {
  private readonly api = inject(EnrollmentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  readonly id = input.required<string>();

  protected readonly state = toSignal(
    combineLatest([toObservable(this.id), this.reload$]).pipe(
      switchMap(([id]) => loadState(this.api.details(Number(id)))),
    ),
    { initialValue: LOADING },
  );

  protected reload(): void {
    this.reload$.next();
  }

  protected remove(enrollment: EnrollmentDetails): void {
    this.confirm
      .confirmAndRun(
        { title: 'Delete enrollment', message: `Delete enrollment #${enrollment.idEnrollment}?` },
        () => this.api.delete(enrollment.idEnrollment),
        'Enrollment deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => void this.router.navigate(['/enrollments']));
  }
}
