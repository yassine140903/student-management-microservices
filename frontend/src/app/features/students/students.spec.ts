import { SCREEN_TEST_TIMEOUT, Screen } from '../../../testing/screen';

describe('Student screens', { timeout: SCREEN_TEST_TIMEOUT }, () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  it('lists the students and filters them by department', async () => {
    const screen = await Screen.open('/students');
    expect(screen.rows()).toHaveLength(2);
    await screen.filter('Department', 'Informatique');
    expect(screen.rows()).toHaveLength(1);
    expect(screen.rows()[0]).toContain('Trabelsi');
    await screen.filter('Department', 'No department');
    expect(screen.rows()[0]).toContain('Haddad');
    await screen.openRow('Haddad');
    expect(screen.url).toBe('/students/2');
  });

  it('shows a student with the department and enrollments', async () => {
    const screen = await Screen.open('/students/1');
    expect(screen.text).toContain('Amira Trabelsi');
    expect(screen.text).toContain('amira@example.test');
    expect(screen.text).toContain('Informatique');
    expect(screen.text).toContain('GL501');
    await screen.go('/students/2');
    expect(screen.text).toContain('Karim Haddad');
  });

  it('creates a student in a department, with a date of birth', async () => {
    const screen = await Screen.open('/students/new');
    await screen.submit();
    expect(screen.text).toContain('This field is required');
    await screen.type('firstName', 'Sami');
    await screen.type('lastName', 'Gharbi');
    await screen.type('email', 'not-an-email');
    await screen.submit();
    expect(screen.text).toContain('Enter a valid email address');
    await screen.type('email', 'sami@example.test');
    await screen.type('phone', '  ');
    await screen.type('dateOfBirth', '3/9/2004');
    await screen.choose('departmentId', 'Mathematiques');
    await screen.submit();
    expect(screen.url).toMatch(/^\/students\/\d+$/);
    expect(screen.text).toContain('Student created');
    const saved = screen.api.students.at(-1);
    expect(saved).toMatchObject({ firstName: 'Sami', phone: null, departmentId: 2 });
    expect(saved?.dateOfBirth).toBe('2004-03-09');
  });

  it('edits a student, and shows the error when the department is gone', async () => {
    const screen = await Screen.open('/students/1/edit');
    expect(screen.root.querySelector<HTMLInputElement>('[formControlName="email"]')?.value).toBe(
      'amira@example.test',
    );
    await screen.type('address', 'Sfax');
    await screen.submit();
    expect(screen.url).toBe('/students/1');
    expect(screen.text).toContain('Student updated');

    await screen.go('/students/1/edit');
    screen.api.departments = screen.api.departments.filter((d) => d.idDepartment !== 1);
    await screen.submit();
    expect(screen.text).toContain('Department 1 does not exist');
  });

  it('deletes a student from the list and from the detail page', async () => {
    const screen = await Screen.open('/students');
    await screen.rowAction('Haddad', 'Delete');
    await screen.confirm('Delete');
    expect(screen.rows()).toHaveLength(1);
    await screen.rowAction('Trabelsi', 'Edit');
    expect(screen.url).toBe('/students/1/edit');
    await screen.go('/students/1');
    await screen.click('button', 'Delete');
    await screen.confirm('Delete');
    expect(screen.url).toBe('/students');
    expect(screen.text).toContain('No students yet.');
  });

  it('shows the error when the form cannot load its departments', async () => {
    const screen = await Screen.open('/students');
    screen.api.failPaths.set('/departments', 503);
    await screen.go('/students/new');
    expect(screen.text).toContain('Simulated 503 on /departments');
  });
});
