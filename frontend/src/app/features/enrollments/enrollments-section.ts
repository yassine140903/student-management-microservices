import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { Router } from '@angular/router';
import { LoadState } from '../../core/api/load-state';
import { Enrollment } from '../../core/models/enrollment.model';
import { AsyncState } from '../../shared/components/async-state';
import { DataTable, TableColumn } from '../../shared/components/data-table';
import { EmptyState } from '../../shared/components/empty-state';

/** "Enrollments" block of a student or course page; a row opens the enrollment. */
@Component({
  selector: 'app-enrollments-section',
  imports: [AsyncState, DataTable, EmptyState],
  template: `
    <section class="section">
      <h2 class="form-section-title">{{ title() }}</h2>
      <p class="hint">{{ hint() }}</p>
      <app-async-state [state]="state()" (retry)="retry.emit()">
        @if (state().data; as rows) {
          @if (rows.length) {
            <app-data-table [rows]="rows" [columns]="columns()" (rowClick)="open($event)" />
          } @else {
            <app-empty-state [message]="emptyMessage()" />
          }
        }
      </app-async-state>
    </section>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EnrollmentsSection {
  private readonly router = inject(Router);

  readonly title = input.required<string>();
  readonly hint = input.required<string>();
  readonly emptyMessage = input.required<string>();
  readonly state = input.required<LoadState<Enrollment[]>>();
  readonly columns = input.required<TableColumn<Enrollment>[]>();
  readonly retry = output();

  protected open(enrollment: Enrollment): void {
    void this.router.navigate(['/enrollments', enrollment.idEnrollment]);
  }
}
