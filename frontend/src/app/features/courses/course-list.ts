import { ChangeDetectionStrategy, Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { Router, RouterLink } from '@angular/router';
import { BehaviorSubject, switchMap } from 'rxjs';
import { loadState } from '../../core/api/load-state';
import { Course } from '../../core/models/course.model';
import { CourseService } from '../../core/services/course.service';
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
  selector: 'app-course-list',
  imports: [PageHeader, AsyncState, DataTable, EmptyState, MatButton, MatIcon, RouterLink],
  template: `
    <app-page-header title="Courses">
      <a mat-flat-button routerLink="new"><mat-icon>add</mat-icon> New course</a>
    </app-page-header>
    <app-async-state [state]="state()" (retry)="reload()">
      @if (state().data; as courses) {
        @if (courses.length) {
          <app-data-table
            [rows]="courses"
            [columns]="columns"
            [filters]="filters"
            [actions]="actions"
            (rowClick)="open($event)"
          />
        } @else {
          <app-empty-state message="No courses yet." />
        }
      }
    </app-async-state>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class CourseList {
  private readonly api = inject(CourseService);
  private readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  protected readonly state = toSignal(
    this.reload$.pipe(switchMap(() => loadState(this.api.list()))),
    { requireSync: true },
  );

  protected readonly columns: TableColumn<Course>[] = [
    { key: 'id', header: 'ID', value: (c) => c.idCourse },
    { key: 'code', header: 'Code', value: (c) => c.code },
    { key: 'name', header: 'Name', value: (c) => c.name },
    { key: 'credit', header: 'Credits', value: (c) => c.credit },
  ];

  protected readonly filters: TableFilter<Course>[] = [
    {
      key: 'credit',
      label: 'Credits',
      options: [
        { value: 'low', label: '1 to 3' },
        { value: 'mid', label: '4 to 6' },
        { value: 'high', label: '7 or more' },
      ],
      matches: (c, value) =>
        value === 'low'
          ? c.credit <= 3
          : value === 'mid'
            ? c.credit >= 4 && c.credit <= 6
            : c.credit >= 7,
    },
  ];

  protected readonly actions: TableAction<Course>[] = [
    {
      icon: 'edit',
      label: 'Edit',
      run: (c) => void this.router.navigate(['/courses', c.idCourse, 'edit']),
    },
    { icon: 'delete', label: 'Delete', warn: true, run: (c) => this.remove(c) },
  ];

  protected reload(): void {
    this.reload$.next();
  }

  protected open(course: Course): void {
    void this.router.navigate(['/courses', course.idCourse]);
  }

  private remove(course: Course): void {
    this.confirm
      .confirmAndRun(
        { title: 'Delete course', message: `Delete course ${course.code} "${course.name}"?` },
        () => this.api.delete(course.idCourse),
        'Course deleted',
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.reload());
  }
}
