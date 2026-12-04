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
import { Department } from '../../core/models/department.model';
import { Student, StudentPayload } from '../../core/models/student.model';
import { DepartmentService } from '../../core/services/department.service';
import { NotificationService } from '../../core/services/notification.service';
import { StudentService } from '../../core/services/student.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { fieldError } from '../../shared/forms/field-error';
import { emptyToNull, notBlank } from '../../shared/forms/validators';
import { parseDate, toIsoDate } from '../../shared/utils/date';

interface FormContext {
  departments: Department[];
  student: Student | null;
}

@Component({
  selector: 'app-student-form',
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
    <app-page-header [title]="id() ? 'Edit student' : 'New student'" backLink="/students" />
    <app-async-state [state]="context()" (retry)="load()">
      <form class="form" [formGroup]="form" (ngSubmit)="submit()">
        <div class="form-row">
          <mat-form-field>
            <mat-label>First name</mat-label>
            <input matInput formControlName="firstName" />
            <mat-error>{{ fieldError(form.controls.firstName) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Last name</mat-label>
            <input matInput formControlName="lastName" />
            <mat-error>{{ fieldError(form.controls.lastName) }}</mat-error>
          </mat-form-field>
        </div>
        <div class="form-row">
          <mat-form-field>
            <mat-label>Email</mat-label>
            <input matInput type="email" formControlName="email" />
            <mat-error>{{ fieldError(form.controls.email) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Phone</mat-label>
            <input matInput formControlName="phone" />
            <mat-error>{{ fieldError(form.controls.phone) }}</mat-error>
          </mat-form-field>
        </div>
        <div class="form-row">
          <mat-form-field>
            <mat-label>Date of birth</mat-label>
            <input matInput [matDatepicker]="picker" [max]="today" formControlName="dateOfBirth" />
            <mat-datepicker-toggle matIconSuffix [for]="picker" />
            <mat-datepicker #picker startView="multi-year" />
            <mat-error>{{ fieldError(form.controls.dateOfBirth) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Department</mat-label>
            <mat-select formControlName="departmentId">
              <mat-option [value]="null">None</mat-option>
              @for (department of context().data?.departments; track department.idDepartment) {
                <mat-option [value]="department.idDepartment">{{ department.name }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
        </div>
        <mat-form-field>
          <mat-label>Address</mat-label>
          <input matInput formControlName="address" />
          <mat-error>{{ fieldError(form.controls.address) }}</mat-error>
        </mat-form-field>
        <div class="form-actions">
          <button mat-flat-button type="submit" [disabled]="saving()">Save</button>
          <a mat-button routerLink="/students">Cancel</a>
        </div>
      </form>
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class StudentForm implements OnInit {
  private readonly api = inject(StudentService);
  private readonly departmentService = inject(DepartmentService);
  private readonly router = inject(Router);
  private readonly notify = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly id = input<string>();

  protected readonly today = new Date();
  protected readonly fieldError = fieldError;
  protected readonly saving = signal(false);
  protected readonly context = signal<LoadState<FormContext>>({
    loading: true,
    data: null,
    error: null,
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(30)]],
    dateOfBirth: [null as Date | null],
    address: ['', [Validators.maxLength(255)]],
    departmentId: [null as number | null],
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    const id = this.id();
    loadState(
      forkJoin({
        departments: this.departmentService.list(),
        student: id ? this.api.get(Number(id)) : of(null),
      }),
    )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((state) => {
        this.context.set(state);
        const student = state.data?.student;
        if (student) {
          this.form.setValue({
            firstName: student.firstName,
            lastName: student.lastName,
            email: student.email,
            phone: student.phone ?? '',
            dateOfBirth: parseDate(student.dateOfBirth),
            address: student.address ?? '',
            departmentId: student.departmentId,
          });
        }
      });
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const id = this.id();
    const value = this.form.getRawValue();
    const payload: StudentPayload = {
      firstName: value.firstName.trim(),
      lastName: value.lastName.trim(),
      email: value.email.trim(),
      phone: emptyToNull(value.phone),
      dateOfBirth: value.dateOfBirth ? toIsoDate(value.dateOfBirth) : null,
      address: emptyToNull(value.address),
      departmentId: value.departmentId,
    };
    const request = id ? this.api.update(Number(id), payload) : this.api.create(payload);
    this.saving.set(true);
    request
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (student) => {
          this.notify.success(id ? 'Student updated' : 'Student created');
          void this.router.navigate(['/students', student.idStudent]);
        },
        error: (error: unknown) => this.notify.error(error),
      });
  }
}
