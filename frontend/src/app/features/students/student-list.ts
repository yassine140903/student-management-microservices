import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, forkJoin, switchMap } from 'rxjs';
import { loadState } from '../../core/api/load-state';
import { Student } from '../../core/models/student.model';
import { DepartmentService } from '../../core/services/department.service';
import { StudentService } from '../../core/services/student.service';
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

@Component({
  selector: 'app-student-list',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
  template: `
    <app-page-header title="Students">
      <a mat-flat-button routerLink="new"><mat-icon>add</mat-icon> New student</a>
    </app-page-header>
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as data) {
        @if (data.students.length) {
          <app-data-table
            [rows]="data.students"
            [columns]="columns"
            [filters]="filters()"
            [actions]="actions"
            (rowClick)="open($event)"
          />
        } @else {
          <app-empty-state message="No students yet." />
        }
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class StudentList {
  private readonly api = inject(StudentService);
  private readonly departmentService = inject(DepartmentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  protected readonly state = toSignal(
    this.reload$.pipe(
      switchMap(() =>
        loadState(
          forkJoin({ students: this.api.list(), departments: this.departmentService.list() }),
        ),
      ),
    ),
    { requireSync: true },
  );

  protected readonly columns: TableColumn<Student>[] = [
    { key: 'id', header: 'ID', value: (s) => s.idStudent },
    { key: 'lastName', header: 'Last name', value: (s) => s.lastName },
    { key: 'firstName', header: 'First name', value: (s) => s.firstName },
    { key: 'email', header: 'Email', value: (s) => s.email },
    { key: 'department', header: 'Department', value: (s) => s.departmentName },
    { key: 'birth', header: 'Date of birth', value: (s) => s.dateOfBirth, type: 'date' },
  ];

  protected readonly filters = computed((): TableFilter<Student>[] => [
    {
      key: 'department',
      label: 'Department',
      options: [
        ...(this.state().data?.departments ?? []).map((d) => ({
          value: String(d.idDepartment),
          label: d.name,
        })),
        { value: 'none', label: 'No department' },
      ],
      matches: (s, value) =>
        value === 'none' ? s.departmentId === null : String(s.departmentId) === value,
    },
  ]);

  protected readonly actions: TableAction<Student>[] = [
    {
      icon: 'edit',
      label: 'Edit',
      run: (s) => void this.router.navigate(['/students', s.idStudent, 'edit']),
    },
    { icon: 'delete', label: 'Delete', warn: true, run: (s) => this.remove(s) },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected open(student: Student): void {
    void this.router.navigate(['/students', student.idStudent]);
  }

  private remove(student: Student): void {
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
      .subscribe(() => this.reload());
  }
}
