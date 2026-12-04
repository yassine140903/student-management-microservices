import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  inject,
  input,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { Router, RouterLink } from '@angular/router';
import { finalize, forkJoin, of } from 'rxjs';
import { LoadState, loadState } from '../../core/api/load-state';
import { Course } from '../../core/models/course.model';
import {
  ENROLLMENT_STATUSES,
  Enrollment,
  EnrollmentPayload,
  EnrollmentStatus,
} from '../../core/models/enrollment.model';
import { Student } from '../../core/models/student.model';
import { CourseService } from '../../core/services/course.service';
import { EnrollmentService } from '../../core/services/enrollment.service';
import { NotificationService } from '../../core/services/notification.service';
import { StudentService } from '../../core/services/student.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { fieldError } from '../../shared/forms/field-error';
import { parseDate, toIsoDate } from '../../shared/utils/date';

interface FormContext {
  students: Student[];
  courses: Course[];
  enrollment: Enrollment | null;
}

@Component({
  selector: 'app-enrollment-form',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButton,
    MatDatepickerModule,
    MatFormFieldModule,
    MatInput,
    MatSelectModule,
    PageHeader,
    AsyncState,
  ],
  template: `
    <app-page-header
      [title]="id() ? 'Edit enrollment' : 'New enrollment'"
      backLink="/enrollments"
    />
    <app-async-state [state]="context()" (retry)="load()">
      <form class="form" [formGroup]="form" (ngSubmit)="submit()">
        <mat-form-field>
          <mat-label>Student</mat-label>
          <mat-select formControlName="studentId">
            @for (student of context().data?.students; track student.idStudent) {
              <mat-option [value]="student.idStudent">
                {{ student.lastName }} {{ student.firstName }} ({{ student.email }})
              </mat-option>
            }
          </mat-select>
          <mat-error>{{ fieldError(form.controls.studentId) }}</mat-error>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Course</mat-label>
          <mat-select formControlName="courseId">
            @for (course of context().data?.courses; track course.idCourse) {
              <mat-option [value]="course.idCourse"
                >{{ course.code }} · {{ course.name }}</mat-option
              >
            }
          </mat-select>
          <mat-error>{{ fieldError(form.controls.courseId) }}</mat-error>
        </mat-form-field>
        <div class="form-row">
          <mat-form-field>
            <mat-label>Date</mat-label>
            <input matInput [matDatepicker]="picker" formControlName="enrollmentDate" />
            <mat-datepicker-toggle matIconSuffix [for]="picker" />
            <mat-datepicker #picker />
            <mat-hint>Empty: today</mat-hint>
            <mat-error>{{ fieldError(form.controls.enrollmentDate) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Status</mat-label>
            <mat-select formControlName="status">
              @for (status of statuses; track status) {
                <mat-option [value]="status">{{ status }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Grade (0 to 20)</mat-label>
            <input matInput type="number" min="0" max="20" step="0.25" formControlName="grade" />
            <mat-error>{{ fieldError(form.controls.grade) }}</mat-error>
          </mat-form-field>
        </div>
        <p class="hint">
          Saving asks student-service and course-service (through Feign) that both exist. If one of
          them is down, the enrollment is refused with 503 and nothing is saved.
        </p>
        <div class="form-actions">
          <button mat-flat-button type="submit" [disabled]="saving()">Save</button>
          <a mat-button routerLink="/enrollments">Cancel</a>
        </div>
      </form>
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class EnrollmentForm implements OnInit {
  private readonly api = inject(EnrollmentService);
  private readonly studentService = inject(StudentService);
  private readonly courseService = inject(CourseService);
  private readonly router = inject(Router);
  private readonly notify = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly id = input<string>();

  protected readonly statuses = ENROLLMENT_STATUSES;
  protected readonly fieldError = fieldError;
  protected readonly saving = signal(false);
  protected readonly context = signal<LoadState<FormContext>>({
    loading: true,
    data: null,
    error: null,
  });

  protected readonly form = inject(FormBuilder).group({
    studentId: [null as number | null, Validators.required],
    courseId: [null as number | null, Validators.required],
    enrollmentDate: [null as Date | null],
    status: ['ACTIVE' as EnrollmentStatus, Validators.required],
    grade: [null as number | null, [Validators.min(0), Validators.max(20)]],
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    const id = this.id();
    loadState(
      forkJoin({
        students: this.studentService.list(),
        courses: this.courseService.list(),
        enrollment: id ? this.api.get(Number(id)) : of(null),
      }),
    )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((state) => {
        this.context.set(state);
        const enrollment = state.data?.enrollment;
        if (enrollment) {
          this.form.setValue({
            studentId: enrollment.studentId,
            courseId: enrollment.courseId,
            enrollmentDate: parseDate(enrollment.enrollmentDate),
            status: enrollment.status,
            grade: enrollment.grade,
          });
        }
      });
  }

  protected submit(): void {
    const value = this.form.getRawValue();
    if (this.form.invalid || value.studentId === null || value.courseId === null) {
      this.form.markAllAsTouched();
      return;
    }
    const id = this.id();
    const payload: EnrollmentPayload = {
      studentId: value.studentId,
      courseId: value.courseId,
      enrollmentDate: value.enrollmentDate ? toIsoDate(value.enrollmentDate) : null,
      status: value.status,
      grade: value.grade,
    };
    const request = id ? this.api.update(Number(id), payload) : this.api.create(payload);
    this.saving.set(true);
    request
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (enrollment) => {
          this.notify.success(id ? 'Enrollment updated' : 'Enrollment created');
          void this.router.navigate(['/enrollments', enrollment.idEnrollment]);
        },
        error: (error: unknown) => this.notify.error(error),
      });
  }
}
