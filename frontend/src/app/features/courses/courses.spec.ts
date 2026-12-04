import { SCREEN_TEST_TIMEOUT, Screen } from '../../../testing/screen';

describe('Course screens', { timeout: SCREEN_TEST_TIMEOUT }, () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.querySelector('.cdk-overlay-container')?.replaceChildren();
  });

  it('lists the courses, filters them by credits and opens one', async () => {
    const screen = await Screen.open('/courses');
    expect(screen.rows()).toHaveLength(3);
    await screen.filter('Credits', '1 to 3');
    expect(screen.rows().map((r) => r.includes('GL501'))).toEqual([true]);
    await screen.filter('Credits', '4 to 6');
    expect(screen.rows()[0]).toContain('MA402');
    await screen.filter('Credits', '7 or more');
    expect(screen.rows()[0]).toContain('PR900');
    await screen.openRow('PR900');
    expect(screen.url).toBe('/courses/3');
  });

  it('shows a course with its enrolled students, and opens an enrollment', async () => {
    const screen = await Screen.open('/courses/1');
    expect(screen.text).toContain('GL501 · Architecture');
    expect(screen.text).toContain('Microservices');
    expect(screen.text).toContain('Amira Trabelsi');
    await screen.openRow('Amira Trabelsi');
    expect(screen.url).toBe('/enrollments/1');
  });

  it('says when no student is enrolled, and still shows the course when enrollments fail', async () => {
    const screen = await Screen.open('/courses/3');
    expect(screen.text).toContain('No student is enrolled in this course.');
    screen.api.failPaths.set('/enrollments', 503);
    await screen.go('/courses/2');
    expect(screen.text).toContain('MA402 · Statistics');
    expect(screen.text).toContain('Simulated 503 on /enrollments');
  });

  it('creates a course, with validation of the credits', async () => {
    const screen = await Screen.open('/courses/new');
    await screen.type('code', 'IA600');
    await screen.type('name', 'Machine learning');
    await screen.type('credit', '30');
    await screen.submit();
    expect(screen.text).toContain('Must be at most 20');
    await screen.type('credit', '4');
    await screen.type('description', 'Intro');
    await screen.submit();
    expect(screen.url).toMatch(/^\/courses\/\d+$/);
    expect(screen.text).toContain('Course created');
    expect(screen.text).toContain('IA600 · Machine learning');
  });

  it('refuses a duplicate code', async () => {
    const screen = await Screen.open('/courses/2/edit');
    await screen.type('code', 'GL501');
    await screen.submit();
    expect(screen.url).toBe('/courses/2/edit');
    expect(screen.text).toContain('A course with code GL501 already exists');
  });

  it('edits a course', async () => {
    const screen = await Screen.open('/courses/2/edit');
    await screen.type('name', 'Probability');
    await screen.submit();
    expect(screen.url).toBe('/courses/2');
    expect(screen.text).toContain('Course updated');
    expect(screen.text).toContain('MA402 · Probability');
  });

  it('deletes from the list and from the detail page', async () => {
    const screen = await Screen.open('/courses');
    await screen.rowAction('PR900', 'Delete');
    await screen.confirm('Delete');
    expect(screen.rows()).toHaveLength(2);
    await screen.rowAction('MA402', 'Edit');
    expect(screen.url).toBe('/courses/2/edit');
    await screen.go('/courses/2');
    await screen.click('button', 'Delete');
    await screen.confirm('Delete');
    expect(screen.url).toBe('/courses');
    expect(screen.api.courses.map((c) => c.code)).toEqual(['GL501']);
  });

  it('shows the empty list, and an error when the course does not exist', async () => {
    const screen = await Screen.open('/courses/99');
    expect(screen.text).toContain('Course 99 not found');
    screen.api.courses = [];
    await screen.go('/courses');
    expect(screen.text).toContain('No courses yet.');
  });
});
