import { FakeApi } from '../../../testing/fake-api';
import {
  call,
  circuitBreakerState,
  describe as describeCall,
  freePair,
  problemDetail,
  removeEnrollment,
} from './scenario-api';

describe('scenario-api', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('returns status, JSON body and the answering instance', async () => {
    new FakeApi().install();
    const result = await call('GET', '/svc/student-service/lb/whoami');
    expect(result.status).toBe(200);
    expect(result.ok).toBe(true);
    expect(result.instance).toBe('student-1:8082');
    expect(result.json).toEqual({ service: 'student-service', instanceId: 'student-1:8082' });
  });

  it('keeps the raw text when the body is not JSON, and the empty body as null', async () => {
    const api = new FakeApi().install();
    api.chaos.set('course-service', { mode: 'BAD_RESPONSE', delayMs: 0, misroute: false });
    const broken = await call('GET', '/courses/1');
    expect(broken.json).toBeNull();
    expect(broken.text).toContain('truncated');
    const empty = await call('DELETE', '/courses/1');
    expect(empty.json).toBeNull();
  });

  it('gives status 0 when the request never gets an answer', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')));
    const result = await call('GET', '/courses');
    expect(result.status).toBe(0);
    expect(result.text).toBe('Failed to fetch');
    expect(describeCall(result)).toMatch(/^GET \/courses → no answer \(\d+ ms\)$/);
  });

  it('reports a non-Error rejection as text', async () => {
    vi.stubGlobal('fetch', () => Promise.reject('offline'));
    expect((await call('GET', '/courses')).text).toBe('offline');
  });

  it('aborts a request that takes longer than the timeout', async () => {
    vi.stubGlobal(
      'fetch',
      (_url: string, init: RequestInit) =>
        new Promise((_resolve, reject) =>
          init.signal?.addEventListener('abort', () => reject(new Error('aborted'))),
        ),
    );
    const result = await call('GET', '/courses', undefined, 10);
    expect(result.status).toBe(0);
    expect(result.text).toBe('aborted');
  });

  it('reads the detail of a problem, or the start of any other body', () => {
    const base = { method: 'GET', path: '/x', status: 500, ok: false, ms: 1, instance: null };
    expect(problemDetail({ ...base, text: '{}', json: { detail: 'Boom' } })).toBe('Boom');
    expect(problemDetail({ ...base, text: 'plain text', json: null })).toBe('plain text');
  });

  it('names the breaker state, or says why it is unknown', async () => {
    const api = new FakeApi().install();
    expect(await circuitBreakerState('courseClient')).toBe('CLOSED');
    expect(await circuitBreakerState('otherClient')).toBe('not used yet');
    api.failPaths.set('/svc/enrollment-service/actuator', 503);
    expect(await circuitBreakerState('courseClient')).toBe('unknown');
  });

  it('finds no free pair when there are no students', async () => {
    const api = new FakeApi().install();
    api.students = [];
    expect(await freePair()).toBeNull();
  });

  it('tries the clean-up again after a 429, and ignores results without an id', async () => {
    const api = new FakeApi().install();
    api.limitNextEnrollmentDeletes = 1;
    const created = await call('POST', '/enrollments', { studentId: 1, courseId: 3 });
    await removeEnrollment(created);
    expect(api.enrollments.some((e) => e.courseId === 3)).toBe(false);
    const deletes = api.requests.filter((r) => r.method === 'DELETE');
    expect(deletes).toHaveLength(2);
    await removeEnrollment({ ...created, json: null });
    expect(api.requests.filter((r) => r.method === 'DELETE')).toHaveLength(2);
  });
});
