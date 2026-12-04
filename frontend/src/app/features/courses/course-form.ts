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
import { Course, CoursePayload } from '../../core/models/course.model';
import { CourseService } from '../../core/services/course.service';
import { NotificationService } from '../../core/services/notification.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { fieldError } from '../../shared/forms/field-error';
import { emptyToNull, integer, notBlank } from '../../shared/forms/validators';

@Component({
  selector: 'app-course-form',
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
    <app-page-header [title]="id() ? 'Edit course' : 'New course'" backLink="/courses" />
    <app-async-state [state]="existing()" (retry)="load()">
      <form class="form" [formGroup]="form" (ngSubmit)="submit()">
        <div class="form-row">
          <mat-form-field>
            <mat-label>Code</mat-label>
            <input matInput formControlName="code" />
            <mat-hint>2 to 20 letters, digits or dashes (stored in upper case)</mat-hint>
            <mat-error>{{ fieldError(form.controls.code) }}</mat-error>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Credits</mat-label>
            <input matInput type="number" min="1" max="20" step="1" formControlName="credit" />
            <mat-error>{{ fieldError(form.controls.credit) }}</mat-error>
          </mat-form-field>
        </div>
        <mat-form-field>
          <mat-label>Name</mat-label>
          <input matInput formControlName="name" />
          <mat-error>{{ fieldError(form.controls.name) }}</mat-error>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Description</mat-label>
          <textarea matInput rows="3" formControlName="description"></textarea>
          <mat-error>{{ fieldError(form.controls.description) }}</mat-error>
        </mat-form-field>
        <div class="form-actions">
          <button mat-flat-button type="submit" [disabled]="saving()">Save</button>
          <a mat-button routerLink="/courses">Cancel</a>
        </div>
      </form>
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class CourseForm implements OnInit {
  private readonly api = inject(CourseService);
  private readonly router = inject(Router);
  private readonly notify = inject(NotificationService);
  private readonly destroyRef = inject(DestroyRef);

  readonly id = input<string>();

  protected readonly fieldError = fieldError;
  protected readonly saving = signal(false);
  protected readonly existing = signal<LoadState<Course>>({
    loading: false,
    data: null,
    error: null,
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    code: ['', [Validators.required, notBlank, Validators.pattern(/^\s*[A-Za-z0-9-]{2,20}\s*$/)]],
    name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    credit: [3, [Validators.required, Validators.min(1), Validators.max(20), integer]],
    description: ['', [Validators.maxLength(1000)]],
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
          const { code, name, credit, description } = state.data;
          this.form.setValue({ code, name, credit, description: description ?? '' });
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
    const payload: CoursePayload = {
      code: value.code.trim(),
      name: value.name.trim(),
      credit: value.credit,
      description: emptyToNull(value.description),
    };
    const request = id ? this.api.update(Number(id), payload) : this.api.create(payload);
    this.saving.set(true);
    request
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (course) => {
          this.notify.success(id ? 'Course updated' : 'Course created');
          void this.router.navigate(['/courses', course.idCourse]);
        },
        error: (error: unknown) => this.notify.error(error),
      });
  }
}
