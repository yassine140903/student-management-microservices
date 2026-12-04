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
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { LoadState, loadState } from '../../core/api/load-state';
import { Department, DepartmentPayload } from '../../core/models/department.model';
import { DepartmentService } from '../../core/services/department.service';
import { NotificationService } from '../../core/services/notification.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { fieldError } from '../../shared/forms/field-error';
import { emptyToNull, notBlank } from '../../shared/forms/validators';

@Component({
  selector: 'app-department-form',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButton,
    MatFormFieldModule,
    MatInput,
    PageHeader,
    AsyncState,
  ],
  template: `
    <app-page-header
      [title]="id() ? 'Edit department' : 'New department'"
      backLink="/departments"
    />
    <app-async-state [state]="existing()" (retry)="load()">
      <form class="form" [formGroup]="form" (ngSubmit)="submit()">
        <mat-form-field>
          <mat-label>Name</mat-label>
          <input matInput formControlName="name" />
          <mat-error>{{ fieldError(form.controls.name) }}</mat-error>
        </mat-form-field>
        <div class="form-row">
          <mat-form-field>
            <mat-label>Location</mat-label>
            <input matInput formControlName="location" />
            <mat-error>{{ fieldError(form.controls.location) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Phone</mat-label>
            <input matInput formControlName="phone" />
            <mat-error>{{ fieldError(form.controls.phone) }}</mat-error>
          </mat-form-field>
        </div>
        <mat-form-field>
          <mat-label>Head of department</mat-label>
          <input matInput formControlName="head" />
          <mat-error>{{ fieldError(form.controls.head) }}</mat-error>
        </mat-form-field>
        <div class="form-actions">
          <button mat-flat-button type="submit" [disabled]="saving()">Save</button>
          <a mat-button routerLink="/departments">Cancel</a>
        </div>
      </form>
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class DepartmentForm implements OnInit {
  private readonly api = inject(DepartmentService);
  private readonly router = inject(Router);
  private readonly notify = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly id = input<string>();

  protected readonly fieldError = fieldError;
  protected readonly saving = signal(false);
  protected readonly existing = signal<LoadState<Department>>({
    loading: false,
    data: null,
    error: null,
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    location: ['', [Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(30)]],
    head: ['', [Validators.maxLength(255)]],
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    const id = this.id();
    if (!id) {
      return;
    }
    loadState(this.api.get(Number(id)))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((state) => {
        this.existing.set(state);
        if (state.data) {
          const { name, location, phone, head } = state.data;
          this.form.setValue({
            name,
            location: location ?? '',
            phone: phone ?? '',
            head: head ?? '',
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
    const payload: DepartmentPayload = {
      name: value.name,
      location: emptyToNull(value.location),
      phone: emptyToNull(value.phone),
      head: emptyToNull(value.head),
    };
    const request = id ? this.api.update(Number(id), payload) : this.api.create(payload);
    this.saving.set(true);
    request
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (department) => {
          this.notify.success(id ? 'Department updated' : 'Department created');
          void this.router.navigate(['/departments', department.idDepartment]);
        },
        error: (error: unknown) => this.notify.error(error),
      });
  }
}
