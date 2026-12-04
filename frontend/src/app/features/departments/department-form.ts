import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { Department, DepartmentPayload } from '../../core/models/department.model';
import { DepartmentService } from '../../core/services/department.service';
import { AsyncState } from '../../shared/components/async-state';
import { PageHeader } from '../../shared/components/page-header';
import { EntityForm } from '../../shared/forms/entity-form';
import { emptyToNull, notBlank } from '../../shared/forms/validators';

@Component({
  selector: 'app-department-form',
  imports: [
    AsyncState,
    MatButton,
    MatFormFieldModule,
    MatInput,
    PageHeader,
    ReactiveFormsModule,
    RouterLink,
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
export default class DepartmentForm extends EntityForm<Department> {
  private readonly api = inject(DepartmentService);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    location: ['', [Validators.maxLength(255)]],
    phone: ['', [Validators.maxLength(30)]],
    head: ['', [Validators.maxLength(255)]],
  });

  protected fetch(id: number): Observable<Department> {
    return this.api.get(id);
  }

  protected fill({ name, location, phone, head }: Department): void {
    this.form.setValue({ name, location: location ?? '', phone: phone ?? '', head: head ?? '' });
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
    this.save(
      id ? this.api.update(Number(id), payload) : this.api.create(payload),
      { created: 'Department created', updated: 'Department updated' },
      (department) => ['/departments', department.idDepartment],
    );
  }
}
