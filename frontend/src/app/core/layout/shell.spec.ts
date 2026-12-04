import { SCREEN_TEST_TIMEOUT, Screen } from '../../../testing/screen';

describe('Shell and unknown pages', { timeout: SCREEN_TEST_TIMEOUT }, () => {
  afterEach(() => vi.unstubAllGlobals());

  it('shows the navigation and a 404 page for an unknown URL', async () => {
    const screen = await Screen.open('/nowhere');
    for (const link of ['Enrollments', 'Students', 'Courses', 'Departments', 'Test scenarios']) {
      expect(screen.text).toContain(link);
    }
    expect(screen.text).toContain('This page does not exist.');
    await screen.click('a', 'Back to home');
    expect(screen.url).toBe('/enrollments');
  });

  it('reports an unreachable backend in plain words', async () => {
    const screen = await Screen.open('/departments');
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')));
    await screen.go('/courses');
    expect(screen.text).toContain('Cannot reach the server. Is the backend running?');
  });
});
