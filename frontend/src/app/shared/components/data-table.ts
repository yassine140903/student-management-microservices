import { formatDate, formatNumber } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  LOCALE_ID,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { MatIconButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIcon } from '@angular/material/icon';
import { MatInput } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTooltip } from '@angular/material/tooltip';

export type CellValue = string | number | boolean | null;

export interface TableColumn<T> {
  key: string;
  header: string;
  value: (row: T) => CellValue;
  type?: 'text' | 'amount' | 'date' | 'boolean';
}

export interface TableAction<T> {
  icon: string;
  label: string;
  warn?: boolean;
  visible?: (row: T) => boolean;
  run: (row: T) => void;
}

/** A dropdown filter shown above the table. The empty choice ("All") keeps every row. */
export interface TableFilter<T> {
  key: string;
  label: string;
  options: readonly { value: string; label: string }[];
  matches: (row: T, value: string) => boolean;
}

/**
 * Generic list table with a text search over every column, optional dropdown filters,
 * and per-row actions. Search and filters run in the browser on the loaded rows.
 */
@Component({
  selector: 'app-data-table',
  imports: [
    MatTableModule,
    MatIconButton,
    MatIcon,
    MatTooltip,
    MatFormFieldModule,
    MatInput,
    MatSelectModule,
  ],
  template: `
    <div class="toolbar">
      <mat-form-field class="search" subscriptSizing="dynamic" appearance="outline">
        <mat-icon matPrefix>search</mat-icon>
        <mat-label>Search</mat-label>
        <input
          matInput
          type="search"
          [value]="query()"
          (input)="query.set($any($event.target).value)"
          aria-label="Search in the table"
        />
        @if (query()) {
          <button
            matSuffix
            mat-icon-button
            type="button"
            aria-label="Clear search"
            (click)="query.set('')"
          >
            <mat-icon>close</mat-icon>
          </button>
        }
      </mat-form-field>
      @for (filter of filters(); track filter.key) {
        <mat-form-field class="filter" subscriptSizing="dynamic" appearance="outline">
          <mat-label>{{ filter.label }}</mat-label>
          <mat-select
            [value]="filterValues()[filter.key] ?? ''"
            (selectionChange)="setFilter(filter.key, $event.value)"
          >
            <mat-option value="">All</mat-option>
            @for (option of filter.options; track option.value) {
              <mat-option [value]="option.value">{{ option.label }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
      }
      <span class="count" aria-live="polite">
        {{ visibleRows().length }} / {{ rows().length }}
      </span>
    </div>
    <div class="table-container">
      <table mat-table [dataSource]="visibleRows()">
        @for (column of columns(); track column.key) {
          <ng-container [matColumnDef]="column.key">
            <th mat-header-cell *matHeaderCellDef>{{ column.header }}</th>
            <td mat-cell *matCellDef="let row">{{ format(column, row) }}</td>
          </ng-container>
        }
        <ng-container matColumnDef="actions">
          <th mat-header-cell *matHeaderCellDef>
            <span class="cdk-visually-hidden">Actions</span>
          </th>
          <td mat-cell *matCellDef="let row" class="actions">
            @for (action of actions(); track action.label) {
              @if (!action.visible || action.visible(row)) {
                <button
                  mat-icon-button
                  type="button"
                  [class.warn]="action.warn"
                  [matTooltip]="action.label"
                  [attr.aria-label]="action.label"
                  (click)="$event.stopPropagation(); action.run(row)"
                >
                  <mat-icon>{{ action.icon }}</mat-icon>
                </button>
              }
            }
          </td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="displayedColumns()"></tr>
        <tr
          mat-row
          *matRowDef="let row; columns: displayedColumns()"
          (click)="rowClick.emit(row)"
        ></tr>
        <tr class="mat-row no-match" *matNoDataRow>
          <td class="mat-cell" [attr.colspan]="displayedColumns().length">
            No row matches the search / filters.
          </td>
        </tr>
      </table>
    </div>
  `,
  styles: `
    .toolbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
      margin-bottom: 12px;
    }
    .search {
      flex: 1 1 260px;
      max-width: 420px;
    }
    .filter {
      flex: 0 1 200px;
    }
    .count {
      margin-left: auto;
      color: var(--mat-sys-on-surface-variant);
      font-size: 0.875rem;
    }
    .table-container {
      overflow-x: auto;
    }
    table {
      min-width: 100%;
    }
    tr.mat-mdc-row {
      cursor: pointer;
    }
    tr.mat-mdc-row:hover {
      background: var(--mat-sys-surface-container-high);
    }
    .no-match td {
      padding: 16px;
      color: var(--mat-sys-on-surface-variant);
    }
    .actions {
      text-align: right;
      white-space: nowrap;
    }
    .warn {
      color: var(--mat-sys-error);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DataTable<T> {
  private readonly locale = inject(LOCALE_ID);

  readonly rows = input.required<readonly T[]>();
  readonly columns = input.required<readonly TableColumn<T>[]>();
  readonly actions = input<readonly TableAction<T>[]>([]);
  readonly filters = input<readonly TableFilter<T>[]>([]);
  readonly rowClick = output<T>();

  protected readonly query = signal('');
  protected readonly filterValues = signal<Record<string, string | undefined>>({});

  protected readonly displayedColumns = computed(() => [
    ...this.columns().map((column) => column.key),
    'actions',
  ]);

  protected readonly visibleRows = computed(() => {
    const terms = this.query().trim().toLowerCase().split(/\s+/).filter(Boolean);
    const active = this.filters().filter((f) => this.filterValues()[f.key]);
    return this.rows().filter((row) => {
      if (!active.every((f) => f.matches(row, this.filterValues()[f.key] ?? ''))) {
        return false;
      }
      if (!terms.length) {
        return true;
      }
      const text = this.columns()
        .map((column) => this.format(column, row))
        .join(' ')
        .toLowerCase();
      return terms.every((term) => text.includes(term));
    });
  });

  protected setFilter(key: string, value: string): void {
    this.filterValues.update((values) => ({ ...values, [key]: value }));
  }

  protected format(column: TableColumn<T>, row: T): string {
    const value = column.value(row);
    if (value === null || value === '') {
      return '—';
    }
    switch (column.type) {
      case 'amount':
        return formatNumber(Number(value), this.locale, '1.2-2');
      case 'date':
        return formatDate(String(value), 'mediumDate', this.locale);
      case 'boolean':
        return value ? 'Yes' : 'No';
      default:
        return String(value);
    }
  }
}
