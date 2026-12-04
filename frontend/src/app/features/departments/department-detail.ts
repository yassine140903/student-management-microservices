import { ChangeDetectionStrategy, Component, DestroyRef, inject, input } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, combineLatest, forkJoin, switchMap } from 'rxjs';
import { LOADING, loadState } from '../../core/api/load-state';
import { Department } from '../../core/models/department.model';
import { Student } from '../../core/models/student.model';
import { DepartmentService } from '../../core/services/department.service';
import { StudentService } from '../../core/services/student.service';
import { AsyncState } from '../../shared/components/async-state';
import { DataTable, TableColumn } from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

@Component({
  selector: 'app-department-detail',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
  template: `
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as data) {
        <app-page-header [title]="data.department.name" backLink="/departments">
          <a mat-stroked-button routerLink="edit"><mat-icon>edit</mat-icon> Edit</a>
          <button mat-flat-button class="danger" type="button" (click)="remove(data.department)">
            <mat-icon>delete</mat-icon> Delete
          </button>
        </app-page-header>
        <dl class="details">
          <dt>ID</dt>
          <dd>{{ data.department.idDepartment }}</dd>
          <dt>Location</dt>
          <dd>{{ data.department.location ?? '—' }}</dd>
          <dt>Phone</dt>
          <dd>{{ data.department.phone ?? '—' }}</dd>
          <dt>Head</dt>
          <dd>{{ data.department.head ?? '—' }}</dd>
        </dl>
        <section class="section">
          <h2 class="form-section-title">Students ({{ data.students.length }})</h2>
          @if (data.students.length) {
            <app-data-table
              [rows]="data.students"
              [columns]="studentColumns"
              (rowClick)="openStudent($event)"
            />
          } @else {
            <app-empty-state message="No students in this department." />
          }
        </section>
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class DepartmentDetail {
  private readonly api = inject(DepartmentService);
  private readonly studentService = inject(StudentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  readonly id = input.required<string>();

  protected readonly state = toSignal(
    combineLatest([toObservable(this.id), this.reload$]).pipe(
      switchMap(([id]) =>
        loadState(
          forkJoin({
            department: this.api.get(Number(id)),
            students: this.studentService.listByDepartment(Number(id)),
          }),
        ),
      ),
    ),
    { initialValue: LOADING },
  );

  protected readonly studentColumns: TableColumn<Student>[] = [
    { key: 'id', header: 'ID', value: (s) => s.idStudent },
    { key: 'lastName', header: 'Last name', value: (s) => s.lastName },
    { key: 'firstName', header: 'First name', value: (s) => s.firstName },
    { key: 'email', header: 'Email', value: (s) => s.email },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected openStudent(student: Student): void {
    void this.router.navigate(['/students', student.idStudent]);
  }

  protected remove(department: Department): void {
    this.confirm
      .confirmAndRun(
        {
          title: 'Delete department',
          message: `Delete department "${department.name}"? It must have no students left.`,
        },
        () => this.api.delete(department.idDepartment),
        'Department deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => void this.router.navigate(['/departments']));
  }
}
