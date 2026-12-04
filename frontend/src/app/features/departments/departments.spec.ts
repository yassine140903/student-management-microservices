import { SCREEN_TEST_TIMEOUT, Screen } from '../../../testing/screen';

describe('Department screens', { timeout: SCREEN_TEST_TIMEOUT }, () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  it('lists the departments and opens one', async () => {
    const screen = await Screen.open('/departments');
    expect(screen.text).toContain('Informatique');
    expect(screen.text).toContain('Mathematiques');
    await screen.openRow('Informatique');
    expect(screen.url).toBe('/departments/1');
    expect(screen.text).toContain('Students (1)');
    expect(screen.text).toContain('Trabelsi');
    await screen.openRow('Trabelsi');
    expect(screen.url).toBe('/students/1');
  });

  it('creates a department, refuses a blank name and shows a server error', async () => {
    const screen = await Screen.open('/departments/new');
    await screen.submit();
    expect(screen.text).toContain('This field is required');
    await screen.type('name', 'Physique');
    await screen.type('location', 'Bloc C');
    await screen.submit();
    expect(screen.url).toMatch(/^\/departments\/\d+$/);
    expect(screen.text).toContain('Department created');
    expect(screen.text).toContain('Bloc C');

    await screen.go('/departments/new');
    await screen.type('name', 'Physique');
    await screen.submit();
    expect(screen.url).toBe('/departments/new');
    expect(screen.text).toContain('already exists');
  });

  it('edits a department', async () => {
    const screen = await Screen.open('/departments/2/edit');
    expect(screen.root.querySelector<HTMLInputElement>('[formControlName="name"]')?.value).toBe(
      'Mathematiques',
    );
    await screen.type('head', 'Pr. Ben Salah');
    await screen.submit();
    expect(screen.url).toBe('/departments/2');
    expect(screen.text).toContain('Department updated');
    expect(screen.text).toContain('Pr. Ben Salah');
  });

  it('deletes from the list after confirmation, and keeps it when cancelled or refused', async () => {
    const screen = await Screen.open('/departments');
    await screen.rowAction('Mathematiques', 'Delete');
    await screen.confirm('Cancel');
    expect(screen.api.departments).toHaveLength(2);

    await screen.rowAction('Informatique', 'Delete');
    await screen.confirm('Delete');
    expect(screen.api.departments).toHaveLength(2);
    expect(screen.text).toContain('students');

    await screen.rowAction('Mathematiques', 'Delete');
    await screen.confirm('Delete');
    expect(screen.api.departments.map((d) => d.name)).toEqual(['Informatique']);
    expect(screen.text).toContain('Department deleted');
  });

  it('deletes from the detail page and goes back to the list', async () => {
    const screen = await Screen.open('/departments/2');
    await screen.click('button', 'Delete');
    await screen.confirm('Delete');
    expect(screen.url).toBe('/departments');
  });

  it('goes to the edit page from the list', async () => {
    const screen = await Screen.open('/departments');
    await screen.rowAction('Mathematiques', 'Edit');
    expect(screen.url).toBe('/departments/2/edit');
  });

  it('shows an error with a retry button when the list cannot load', async () => {
    const screen = await Screen.open('/departments');
    screen.api.failPaths.set('/departments', 503);
    await screen.go('/departments/1');
    expect(screen.text).toContain('Simulated 503');
    screen.api.failPaths.clear();
    await screen.click('button', 'Retry');
    expect(screen.text).toContain('Informatique');
  });
});
