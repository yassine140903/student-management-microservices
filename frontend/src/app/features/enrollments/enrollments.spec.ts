import { SCREEN_TEST_TIMEOUT, Screen } from '../../../testing/screen';

describe('Enrollment screens', { timeout: SCREEN_TEST_TIMEOUT }, () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  it('opens on the enrollment list, filters it and opens a row', async () => {
    const screen = await Screen.open('/');
    expect(screen.url).toBe('/enrollments');
    expect(screen.rows()).toHaveLength(2);
    await screen.filter('Status', 'COMPLETED');
    expect(screen.rows()).toHaveLength(1);
    await screen.filter('Status', 'All');
    await screen.filter('Student', 'Karim Haddad');
    expect(screen.rows()[0]).toContain('MA402');
    await screen.filter('Student', 'All');
    await screen.filter('Course', 'GL501');
    expect(screen.rows()[0]).toContain('Amira Trabelsi');
    await screen.openRow('Amira Trabelsi');
    expect(screen.url).toBe('/enrollments/1');
  });

  it('flags the list and the detail as degraded when course-service is down', async () => {
    const screen = await Screen.open('/enrollments');
    screen.api.chaos.set('course-service', { mode: 'UNAVAILABLE', delayMs: 0, misroute: false });
    await screen.go('/enrollments/1');
    expect(screen.text).toContain('Part of this page is temporarily unavailable');
    expect(screen.text).toContain('Not available.');
    await screen.go('/enrollments');
    expect(screen.text).toContain('Student or course names are temporarily unavailable');
    expect(screen.rows()[0]).toContain('#1');
  });

  it('shows an enrollment with its student and course, and links to them', async () => {
    const screen = await Screen.open('/enrollments/1');
    expect(screen.text).toContain('Enrollment #1');
    expect(screen.text).toContain('14.50');
    expect(screen.text).toContain('GL501 · Architecture');
    await screen.click('a', 'Amira Trabelsi');
    expect(screen.url).toBe('/students/1');
    await screen.go('/enrollments/2');
    expect(screen.text).toContain('—');
  });

  it('creates an enrollment, refuses a duplicate and an incomplete form', async () => {
    const screen = await Screen.open('/enrollments/new');
    await screen.submit();
    expect(screen.text).toContain('This field is required');
    await screen.choose('studentId', 'Haddad');
    await screen.choose('courseId', 'MA402');
    await screen.submit();
    expect(screen.text).toContain('Student 2 is already enrolled in course 2');
    await screen.choose('courseId', 'PR900');
    await screen.type('enrollmentDate', '11/2/2026');
    await screen.type('grade', '12');
    await screen.submit();
    expect(screen.url).toMatch(/^\/enrollments\/\d+$/);
    expect(screen.text).toContain('Enrollment created');
    expect(screen.api.enrollments.at(-1)).toMatchObject({
      studentId: 2,
      courseId: 3,
      enrollmentDate: '2026-11-02',
      grade: 12,
      status: 'ACTIVE',
    });
  });

  it('edits an enrollment and shows the 503 when course-service is down', async () => {
    const screen = await Screen.open('/enrollments/2/edit');
    await screen.choose('status', 'COMPLETED');
    await screen.type('grade', '25');
    await screen.submit();
    expect(screen.text).toContain('Must be at most 20');
    await screen.type('grade', '16');
    await screen.submit();
    expect(screen.url).toBe('/enrollments/2');
    expect(screen.text).toContain('Enrollment updated');

    await screen.go('/enrollments/2/edit');
    screen.api.chaos.set('course-service', { mode: 'UNAVAILABLE', delayMs: 0, misroute: false });
    await screen.submit();
    expect(screen.url).toBe('/enrollments/2/edit');
    expect(screen.text).toContain('unavailable');
  });

  it('deletes from the list and from the detail page', async () => {
    const screen = await Screen.open('/enrollments');
    await screen.rowAction('Haddad', 'Delete');
    await screen.confirm('Delete');
    expect(screen.rows()).toHaveLength(1);
    await screen.rowAction('Trabelsi', 'Edit');
    expect(screen.url).toBe('/enrollments/1/edit');
    await screen.go('/enrollments/1');
    await screen.click('button', 'Delete');
    await screen.confirm('Delete');
    expect(screen.url).toBe('/enrollments');
    expect(screen.text).toContain('No enrollments yet.');
  });
});
