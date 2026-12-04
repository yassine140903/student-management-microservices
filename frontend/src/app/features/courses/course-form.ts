import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Course, CoursePayload } from '../../core/models/course.model';
import { CourseService } from '../../core/services/course.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { EntityForm } from '../../shared/forms/entity-form';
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
export default class CourseForm extends EntityForm<Course> {
  private readonly api = inject(CourseService);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    code: ['', [Validators.required, notBlank, Validators.pattern(/^\s*[A-Za-z0-9-]{2,20}\s*$/)]],
    name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    credit: [3, [Validators.required, Validators.min(1), Validators.max(20), integer]],
    description: ['', [Validators.maxLength(1000)]],
  });

  protected fetch(id: number): Observable<Course> {
    return this.api.get(id);
  }

  protected fill({ code, name, credit, description }: Course): void {
    this.form.setValue({ code, name, credit, description: description ?? '' });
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
    this.save(
      id ? this.api.update(Number(id), payload) : this.api.create(payload),
      { created: 'Course created', updated: 'Course updated' },
      (course) => ['/courses', course.idCourse],
    );
  }
}
