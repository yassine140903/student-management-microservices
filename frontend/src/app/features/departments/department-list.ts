import { ChangeDetectionStrategy, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, switchMap } from 'rxjs';
import { loadState } from '../../core/api/load-state';
import { Department } from '../../core/models/department.model';
import { DepartmentService } from '../../core/services/department.service';
import { AsyncState } from '../../shared/components/async-state';
import { DataTable, TableAction, TableColumn } from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';
import { PageHeader } from '../../shared/components/page-header';
import { ConfirmService } from '../../shared/dialogs/confirm.service';

@Component({
  selector: 'app-department-list',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
  template: `
    <app-page-header title="Departments">
      <a mat-flat-button routerLink="new"><mat-icon>add</mat-icon> New department</a>
    </app-page-header>
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as departments) {
        @if (departments.length) {
          <app-data-table
            [rows]="departments"
            [columns]="columns"
            [actions]="actions"
            (rowClick)="open($event)"
          />
        } @else {
          <app-empty-state message="No departments yet." />
        }
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class DepartmentList {
  private readonly api = inject(DepartmentService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  protected readonly state = toSignal(
    this.reload$.pipe(switchMap(() => loadState(this.api.list()))),
    { requireSync: true },
  );

  protected readonly columns: TableColumn<Department>[] = [
    { key: 'id', header: 'ID', value: (d) => d.idDepartment },
    { key: 'name', header: 'Name', value: (d) => d.name },
    { key: 'location', header: 'Location', value: (d) => d.location },
    { key: 'head', header: 'Head', value: (d) => d.head },
    { key: 'phone', header: 'Phone', value: (d) => d.phone },
  ];

  protected readonly actions: TableAction<Department>[] = [
    {
      icon: 'edit',
      label: 'Edit',
      run: (d) => void this.router.navigate(['/departments', d.idDepartment, 'edit']),
    },
    { icon: 'delete', label: 'Delete', warn: true, run: (d) => this.remove(d) },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected open(department: Department): void {
    void this.router.navigate(['/departments', department.idDepartment]);
  }

  private remove(department: Department): void {
    this.confirm
      .confirmAndRun(
        { title: 'Delete department', message: `Delete department "${department.name}"?` },
        () => this.api.delete(department.idDepartment),
        'Department deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.reload());
  }
}
