import { TestBed } from '@angular/core/testing';
import { DataTable, TableColumn, TableFilter } from './data-table';

interface Row {
  id: number;
  name: string;
  category: string;
}

const rows: Row[] = [
  { id: 1, name: 'Laptop stand', category: 'Office' },
  { id: 2, name: 'Standing desk', category: 'Furniture' },
  { id: 3, name: 'Desk lamp', category: 'Office' },
];

const columns: TableColumn<Row>[] = [
  { key: 'id', header: 'ID', value: (r) => r.id },
  { key: 'name', header: 'Name', value: (r) => r.name },
];

const filters: TableFilter<Row>[] = [
  {
    key: 'category',
    label: 'Category',
    options: [
      { value: 'Office', label: 'Office' },
      { value: 'Furniture', label: 'Furniture' },
    ],
    matches: (r, value) => r.category === value,
  },
];

async function setup() {
  const fixture = TestBed.createComponent(DataTable<Row>);
  fixture.componentRef.setInput('rows', rows);
  fixture.componentRef.setInput('columns', columns);
  fixture.componentRef.setInput('filters', filters);
  await fixture.whenStable();
  const element: HTMLElement = fixture.nativeElement;
  const table = fixture.componentInstance as unknown as {
    query: { set(v: string): void };
    setFilter(key: string, value: string): void;
  };
  const visibleNames = async () => {
    fixture.detectChanges();
    await fixture.whenStable();
    return [...element.querySelectorAll('tr.mat-mdc-row td:nth-child(2)')].map((td) =>
      td.textContent?.trim(),
    );
  };
  return { element, table, visibleNames };
}

describe('DataTable search and filters', () => {
  it('shows every row and the count when nothing is filtered', async () => {
    const { element, visibleNames } = await setup();
    expect(await visibleNames()).toEqual(['Laptop stand', 'Standing desk', 'Desk lamp']);
    expect(element.querySelector('.count')?.textContent?.trim()).toBe('3 / 3');
  });

  it('searches every column, case-insensitive, all words must match', async () => {
    const { table, visibleNames } = await setup();
    table.query.set('DESK');
    expect(await visibleNames()).toEqual(['Standing desk', 'Desk lamp']);
    table.query.set('desk lamp');
    expect(await visibleNames()).toEqual(['Desk lamp']);
    table.query.set('2');
    expect(await visibleNames()).toEqual(['Standing desk']);
  });

  it('combines a dropdown filter with the search', async () => {
    const { table, visibleNames } = await setup();
    table.setFilter('category', 'Office');
    expect(await visibleNames()).toEqual(['Laptop stand', 'Desk lamp']);
    table.query.set('lamp');
    expect(await visibleNames()).toEqual(['Desk lamp']);
    table.setFilter('category', '');
    table.query.set('');
    expect(await visibleNames()).toHaveLength(3);
  });

  it('shows a message when nothing matches', async () => {
    const { element, table, visibleNames } = await setup();
    table.query.set('nothing like this');
    expect(await visibleNames()).toEqual([]);
    expect(element.textContent).toContain('No row matches');
  });
});
