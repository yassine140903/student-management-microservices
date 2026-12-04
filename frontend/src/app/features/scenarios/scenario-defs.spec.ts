import { FakeApi } from '../../../testing/fake-api';
import { SCENARIOS } from './scenario-defs';
import { RunContext, Step, Visual } from './scenario-model';

interface Run {
  steps: Step[];
  visuals: Visual[];
}

/** Runs one scenario against the fake gateway; its sleeps move the fake clock instead of waiting. */
async function run(id: string, api: FakeApi, stopAfterSteps = Infinity): Promise<Run> {
  const scenario = SCENARIOS.find((s) => s.id === id);
  if (!scenario) {
    throw new Error(`No scenario ${id}`);
  }
  const result: Run = { steps: [], visuals: [] };
  const ctx: RunContext = {
    step: (label, tone, detail) => result.steps.push({ label, tone, detail }),
    visual: (visual) => {
      result.visuals = [...result.visuals.filter((v) => v.title !== visual.title), visual];
    },
    sleep: async (ms) => api.advance(ms),
    stopped: () => result.steps.length >= stopAfterSteps,
    elapsed: () => `${(api.clock / 1000).toFixed(1)} s`,
  };
  await scenario.run(ctx);
  return result;
}

const tones = (r: Run) => r.steps.map((s) => s.tone);
const passed = (r: Run) => !tones(r).includes('fail') && !tones(r).includes('warn');

describe('Test scenarios against a healthy system', () => {
  let api: FakeApi;

  beforeEach(() => {
    api = new FakeApi().install().useFakeClock();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('lists 12 scenarios with unique ids', () => {
    expect(SCENARIOS).toHaveLength(12);
    expect(new Set(SCENARIOS.map((s) => s.id)).size).toBe(12);
  });

  it('1 CRUD: create, read, update, delete, then 404', async () => {
    const r = await run('crud', api);
    expect(passed(r)).toBe(true);
    expect(r.steps).toHaveLength(5);
    expect(r.steps[4].label).toContain('404');
  });

  it('2 Feign: the enrollment gets the names, an unknown course gives 404, then clean-up', async () => {
    const before = api.enrollments.length;
    const r = await run('feign', api);
    expect(passed(r)).toBe(true);
    expect(r.steps[2].label).toContain('Student "Amira Trabelsi"');
    expect(api.enrollments).toHaveLength(before);
  });

  it('3 load balancing: both instances answer, through the gateway and through Feign', async () => {
    const r = await run('lb', api);
    expect(passed(r)).toBe(true);
    expect(r.visuals.map((v) => v.title)).toEqual([
      'Gateway → student-service',
      'enrollment-service (Feign) → student-service',
    ]);
  });

  it('4 rate limiter: 5 pass, 7 get 429, then a call passes again', async () => {
    const r = await run('ratelimit', api);
    expect(passed(r)).toBe(true);
    expect(r.steps[0].label).toBe('5 passed, 7 refused with 429');
    expect(r.steps[1].detail).toContain('Too many requests');
  });

  it('5 unavailable: 503 after the retries, the list is degraded, then everything is reset', async () => {
    const r = await run('unavailable', api);
    expect(passed(r)).toBe(true);
    expect(r.steps.find((s) => s.label.startsWith('GET /enrollments'))?.detail).toContain(
      'flagged degraded',
    );
    expect(api.chaos.get('course-service')?.mode).toBe('NONE');
  });

  it('6 latency: 503 after about 15 s', async () => {
    const r = await run('latency', api);
    expect(passed(r)).toBe(true);
    expect(r.steps.some((s) => s.label.startsWith('Took 14.8 s'))).toBe(true);
  });

  it('7 bad response: the raw body is broken and the enrollment fails fast', async () => {
    const r = await run('badresponse', api);
    expect(passed(r)).toBe(true);
    expect(r.steps[2].detail).toContain('truncated payload');
  });

  it('8 misconfiguration: 503, then the same request succeeds once fixed', async () => {
    const before = api.enrollments.length;
    const r = await run('misconfig', api);
    expect(passed(r)).toBe(true);
    expect(api.chaos.get('enrollment-service')?.misroute).toBe(false);
    expect(api.enrollments).toHaveLength(before);
  });

  it('9 database: health goes DOWN, then UP on its own', async () => {
    api.healthScript.set('course-service', ['UP', 'DOWN', 'DOWN', 'UP']);
    const r = await run('database', api);
    expect(passed(r)).toBe(true);
    const timeline = r.visuals[0];
    expect(timeline.kind).toBe('timeline');
    expect(timeline.items.map((i) => i.label)).toEqual([
      'course-service: UP (course-1:8081)',
      'course-service: DOWN (course-1:8081)',
      'course-service: UP (course-1:8081)',
    ]);
  });

  it('10 circuit breaker: CLOSED → OPEN → HALF_OPEN → CLOSED', async () => {
    const r = await run('circuitbreaker', api);
    expect(passed(r)).toBe(true);
    const labels = r.visuals[0].items.map((i) => i.label);
    expect(labels[0]).toBe('Start → CLOSED');
    expect(labels.some((l) => l.endsWith('→ OPEN'))).toBe(true);
    expect(labels).toContain('After the wait → HALF_OPEN');
    expect(r.steps.at(-1)?.label).toBe('Final state: CLOSED');
  });

  it('11 recovery: the service crashes and comes back', async () => {
    const r = await run('recovery', api);
    expect(passed(r)).toBe(true);
    expect(r.visuals[0].items.map((i) => i.label)).toEqual([
      'course-service: NO ANSWER',
      'course-service: UP (course-1:8081)',
    ]);
  });

  it('12 CQRS: 202, then the projection answers', async () => {
    const r = await run('cqrs', api);
    expect(passed(r)).toBe(true);
    expect(r.steps[0].detail).toMatch(/^Aggregate id: course-\d+$/);
    expect(r.steps[1].detail).toContain('CQRS course (scenario)');
  });
});

describe('Test scenarios when something is wrong', () => {
  let api: FakeApi;

  beforeEach(() => {
    api = new FakeApi().install().useFakeClock();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('every scenario that enrolls stops when no student/course pair is free', async () => {
    api.courses = [];
    for (const id of [
      'feign',
      'unavailable',
      'latency',
      'badresponse',
      'misconfig',
      'circuitbreaker',
    ]) {
      const r = await run(id, api);
      expect(r.steps).toEqual([
        {
          label: 'No student/course pair without an ACTIVE enrollment: add a course or a student',
          tone: 'fail',
          detail: undefined,
        },
      ]);
    }
  });

  it('CRUD stops when the department cannot be created', async () => {
    api.failPaths.set('/departments', 503);
    const r = await run('crud', api);
    expect(tones(r)).toEqual(['fail']);
  });

  it('load balancing warns when a single instance answers', async () => {
    api.failPaths.set('/svc/student-service/lb', 503);
    api.failPaths.set('/svc/enrollment-service/lb', 503);
    const r = await run('lb', api);
    expect(tones(r)).toEqual(['warn', 'warn', 'warn']);
    expect(r.steps[2].label).toContain('Only one instance answered');
  });

  it('the database scenario reports when the user stops watching', async () => {
    const r = await run('database', api, 1);
    expect(r.steps.at(-1)).toEqual({ label: 'Stopped watching', tone: 'warn', detail: undefined });
  });

  it('recovery fails when the service never comes back', async () => {
    api.healthScript.set(
      'course-service',
      Array.from({ length: 400 }, () => 'DOWN'),
    );
    const r = await run('recovery', api);
    expect(r.steps.at(-1)?.tone).toBe('fail');
  });

  it('CQRS fails when the command is refused, or the projection never answers', async () => {
    api.failPaths.set('/cqrs', 503);
    expect(tones(await run('cqrs', api))).toEqual(['fail']);
  });

  it('CQRS reports a projection that never shows the course', async () => {
    api.failPaths.set('/cqrs/courses/', 404);
    const r = await run('cqrs', api);
    expect(r.steps.at(-1)).toEqual({
      label: 'The projection did not return the course',
      tone: 'fail',
      detail: undefined,
    });
  });
});
