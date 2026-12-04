import {
  CallResult,
  Pair,
  ServiceName,
  call,
  circuitBreakerState,
  closeCircuitBreaker,
  createEnrollment,
  describe,
  freePair,
  problemDetail,
  removeEnrollment,
  resetChaos,
  setChaos,
  svc,
} from './scenario-api';
import { RunContext, Scenario, Tone } from './scenario-model';

const expect = (result: CallResult, wanted: (status: number) => boolean): Tone =>
  wanted(result.status) ? 'ok' : 'fail';
const is2xx = (status: number) => status >= 200 && status < 300;

async function pairOrFail(ctx: RunContext): Promise<Pair | null> {
  const pair = await freePair();
  if (pair === null) {
    ctx.step(
      'No student/course pair without an ACTIVE enrollment: add a course or a student',
      'fail',
    );
  } else {
    ctx.step(
      `Enrolling ${pair.student} (#${pair.studentId}) in ${pair.course} (#${pair.courseId})`,
      'info',
    );
  }
  return pair;
}

/** Counts how many instances answered, for the load-balancing bars. */
function countBy(values: string[]): { label: string; value: number }[] {
  const counts = new Map<string, number>();
  values.forEach((v) => counts.set(v, (counts.get(v) ?? 0) + 1));
  return [...counts.entries()].map(([label, value]) => ({ label, value }));
}

/** Polls a service's health through the gateway; records every change on a timeline. */
async function watchHealth(
  ctx: RunContext,
  service: ServiceName,
  title: string,
  until: (seenDown: boolean, up: boolean) => boolean,
  maxSeconds: number,
): Promise<boolean> {
  const timeline: { at: string; label: string; tone: Tone }[] = [];
  let last = '';
  let seenDown = false;
  const deadline = Date.now() + maxSeconds * 1000;
  while (Date.now() < deadline && !ctx.stopped()) {
    const health = await call('GET', svc(service, '/actuator/health'), undefined, 4000);
    const status =
      (health.json as { status?: string } | null)?.status ??
      (health.status === 0 ? 'NO ANSWER' : `HTTP ${health.status}`);
    const up = status === 'UP';
    seenDown ||= !up;
    const label = `${service}: ${status}${health.instance ? ` (${health.instance})` : ''}`;
    if (label !== last) {
      timeline.push({ at: ctx.elapsed(), label, tone: up ? 'ok' : 'fail' });
      ctx.visual({ kind: 'timeline', title, items: [...timeline] });
      last = label;
    }
    if (until(seenDown, up)) {
      return true;
    }
    await ctx.sleep(1000);
  }
  return false;
}

export const SCENARIOS: Scenario[] = [
  {
    id: 'crud',
    concept: 'REST API via the gateway',
    title: 'CRUD through the API gateway',
    summary:
      'Creates, reads, updates and deletes a department through http://…/api → API gateway → student-service.',
    expected: 'POST, GET, PUT, DELETE answer 2xx; reading the deleted department answers 404.',
    async run(ctx) {
      const name = `Scenario ${new Date().toLocaleTimeString()}`;
      const created = await call('POST', '/departments', {
        name,
        location: 'Bloc S',
        head: 'Scenario',
      });
      ctx.step(describe(created), expect(created, is2xx), 'Create');
      const id = (created.json as { idDepartment?: number } | null)?.idDepartment;
      if (!id) {
        return;
      }
      await ctx.sleep(300);
      const read = await call('GET', `/departments/${id}`);
      ctx.step(describe(read), expect(read, is2xx), `Read: answered by ${read.instance ?? '?'}`);
      await ctx.sleep(300);
      const updated = await call('PUT', `/departments/${id}`, {
        name,
        location: 'Bloc T',
        head: 'Scenario (updated)',
      });
      ctx.step(describe(updated), expect(updated, is2xx), 'Update: location Bloc S → Bloc T');
      await ctx.sleep(300);
      const deleted = await call('DELETE', `/departments/${id}`);
      ctx.step(describe(deleted), expect(deleted, is2xx), 'Delete');
      await ctx.sleep(300);
      const gone = await call('GET', `/departments/${id}`);
      ctx.step(
        describe(gone),
        expect(gone, (s) => s === 404),
        problemDetail(gone),
      );
    },
  },
  {
    id: 'feign',
    concept: 'Synchronous communication (OpenFeign)',
    title: 'Enrollment creation calls student-service and course-service',
    summary:
      'enrollment-service creates an enrollment: it calls student-service and course-service with Feign (service names resolved by Eureka) to check that both exist and to read their names.',
    expected:
      "The enrollment is created with the student's name and the course code filled in; an unknown course id is refused with 404.",
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      const enrollment = await createEnrollment(pair);
      const body = enrollment.json as {
        studentName?: string;
        courseCode?: string;
        status?: string;
      } | null;
      ctx.step(describe(enrollment), expect(enrollment, is2xx), `Status: ${body?.status ?? '?'}`);
      ctx.step(
        `Student "${body?.studentName}", course "${body?.courseCode}"`,
        body?.studentName === pair.student && body?.courseCode === pair.course ? 'ok' : 'fail',
        'Names read from student-service and course-service through Feign',
      );
      const unknown = await call('POST', '/enrollments', {
        studentId: pair.studentId,
        courseId: 999999,
      });
      ctx.step(
        describe(unknown),
        expect(unknown, (s) => s === 404),
        problemDetail(unknown),
      );
      await removeEnrollment(enrollment);
      ctx.step('Clean-up: the test enrollment was deleted', 'info');
    },
  },
  {
    id: 'lb',
    concept: 'Load balancing (Spring Cloud LoadBalancer)',
    title: 'Two student-service instances share the traffic',
    summary:
      'student-service runs twice (student-1, student-2). 10 calls go through the gateway (lb://student-service), then enrollment-service makes 10 Feign calls.',
    expected: 'Both bar charts show the calls spread over student-1 and student-2 (round robin).',
    async run(ctx) {
      const viaGateway: string[] = [];
      for (let i = 0; i < 10 && !ctx.stopped(); i++) {
        const r = await call('GET', svc('student-service', '/lb/whoami'));
        viaGateway.push(r.instance ?? `HTTP ${r.status}`);
        ctx.visual({
          kind: 'bars',
          title: 'Gateway → student-service',
          items: countBy(viaGateway),
        });
      }
      ctx.step(`Gateway: ${viaGateway.join(' → ')}`, new Set(viaGateway).size > 1 ? 'ok' : 'warn');
      const feign = await call('GET', svc('enrollment-service', '/lb/student-calls?n=10'));
      const answeredBy = (feign.json as { answeredBy?: string[] } | null)?.answeredBy ?? [];
      ctx.visual({
        kind: 'bars',
        title: 'enrollment-service (Feign) → student-service',
        items: countBy(answeredBy),
      });
      ctx.step(
        `Feign: ${answeredBy.join(' → ') || describe(feign)}`,
        new Set(answeredBy).size > 1 ? 'ok' : 'warn',
      );
      if (new Set([...viaGateway, ...answeredBy]).size < 2) {
        ctx.step(
          'Only one instance answered: is student-service-2 running and registered in Eureka?',
          'warn',
        );
      }
    },
  },
  {
    id: 'ratelimit',
    concept: 'Resilience4j RateLimiter',
    title: '5 requests per second, then 429',
    summary: 'Sends 12 requests at the same time to GET /courses, then one more after 1.2 s.',
    expected:
      '5 requests pass (green), 7 are refused with 429 (red); after the 1 s refresh a request passes again.',
    async run(ctx) {
      const burst = await Promise.all(Array.from({ length: 12 }, () => call('GET', '/courses')));
      ctx.visual({
        kind: 'tiles',
        title: '12 simultaneous requests',
        items: burst.map((r, i) => ({
          label: `#${i + 1}: ${r.status}`,
          tone: r.status === 429 ? 'fail' : is2xx(r.status) ? 'ok' : 'warn',
        })),
      });
      const passed = burst.filter((r) => is2xx(r.status)).length;
      const limited = burst.filter((r) => r.status === 429).length;
      ctx.step(
        `${passed} passed, ${limited} refused with 429`,
        passed === 5 && limited === 7 ? 'ok' : 'warn',
      );
      const sample = burst.find((r) => r.status === 429);
      if (sample) {
        ctx.step('429 body (RFC 7807)', 'info', problemDetail(sample));
      }
      await ctx.sleep(1200);
      const after = await call('GET', '/courses');
      ctx.step(
        `After 1.2 s: ${describe(after)}`,
        expect(after, is2xx),
        'The limit refreshes every second',
      );
    },
  },
  {
    id: 'unavailable',
    concept: 'Failure 1: service unavailable',
    title: 'course-service unavailable → retry, fallback, degraded read',
    summary:
      'course-service answers 503 to every business call. enrollment-service retries 3 times (500 ms apart), then its fallback answers.',
    expected:
      'Creating an enrollment fails cleanly with 503 (never a fake success); listing enrollments still works, flagged "degraded".',
    manual: {
      note: 'Same failure for real: stop the container instead of using the switch, run the scenario, then start it again.',
      commands: ['docker compose stop course-service', 'docker compose start course-service'],
    },
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      await closeCircuitBreaker('courseClient');
      const chaos = await setChaos('course-service', { mode: 'UNAVAILABLE' });
      ctx.step(`course-service switched to UNAVAILABLE (${chaos.status})`, expect(chaos, is2xx));
      try {
        const enrollment = await createEnrollment(pair);
        ctx.step(
          describe(enrollment),
          expect(enrollment, (s) => s === 503),
          problemDetail(enrollment),
        );
        ctx.step(
          `~${enrollment.ms} ms: 3 attempts with 500 ms waits, then the fallback`,
          enrollment.ms >= 900 ? 'ok' : 'warn',
        );
        const list = await call('GET', '/enrollments');
        const rows = Array.isArray(list.json) ? (list.json as { degraded?: boolean }[]) : [];
        const degraded = rows.filter((e) => e.degraded).length;
        ctx.step(
          describe(list),
          expect(list, is2xx),
          `${rows.length} enrollments returned, ${degraded} flagged degraded (no course names)`,
        );
      } finally {
        await resetChaos('course-service');
        await closeCircuitBreaker('courseClient');
        ctx.step('course-service back to normal, circuit breaker closed', 'info');
      }
    },
  },
  {
    id: 'latency',
    concept: 'Failure 2: latency > 5 s',
    title: 'course-service answers after 6 s → timeout',
    summary:
      "course-service waits 6 s before every business answer. Feign's read timeout is 5 s, so each attempt times out and is retried.",
    expected:
      'After about 15 s (3 attempts, each cut at the 5 s read timeout) the enrollment creation fails with 503.',
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      await closeCircuitBreaker('courseClient');
      await setChaos('course-service', { mode: 'LATENCY', delayMs: 6000 });
      ctx.step('course-service now answers after 6 000 ms', 'info');
      try {
        ctx.step('Creating an enrollment… (about 15 s)', 'info');
        const enrollment = await createEnrollment(pair);
        ctx.step(
          describe(enrollment),
          expect(enrollment, (s) => s === 503),
          problemDetail(enrollment),
        );
        ctx.step(
          `Took ${(enrollment.ms / 1000).toFixed(1)} s: the caller gave up at the 5 s timeout on each attempt`,
          enrollment.ms >= 14_000 && enrollment.ms < 25_000 ? 'ok' : 'warn',
        );
      } finally {
        await resetChaos('course-service');
        await closeCircuitBreaker('courseClient');
        ctx.step('course-service back to normal', 'info');
      }
    },
  },
  {
    id: 'badresponse',
    concept: 'Failure 3: incorrect response',
    title: 'course-service returns an invalid payload',
    summary:
      'course-service answers 200 with a truncated JSON body. Feign cannot decode it; the circuit breaker counts it as a failure and the fallback answers.',
    expected:
      'The raw call shows the broken body; enrollment creation fails fast with 503 instead of using garbage data.',
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      await closeCircuitBreaker('courseClient');
      await setChaos('course-service', { mode: 'BAD_RESPONSE' });
      ctx.step('course-service now returns a broken JSON body', 'info');
      try {
        const raw = await call('GET', `/courses/${pair.courseId}`);
        ctx.step(
          describe(raw),
          raw.json === null ? 'ok' : 'warn',
          `Body: ${raw.text.slice(0, 60)}`,
        );
        const enrollment = await createEnrollment(pair);
        ctx.step(
          describe(enrollment),
          expect(enrollment, (s) => s === 503),
          problemDetail(enrollment),
        );
      } finally {
        await resetChaos('course-service');
        await closeCircuitBreaker('courseClient');
        ctx.step('course-service back to normal', 'info');
      }
    },
  },
  {
    id: 'misconfig',
    concept: 'Failure 4: network / URL misconfiguration',
    title: 'enrollment-service calls misspelled service names',
    summary:
      'enrollment-service switches its Feign clients to "student-servce" and "course-servce" (typos). Eureka knows no such service, so the load balancer has no instance to call.',
    expected:
      'Enrollment creation fails fast with 503; after switching back, the same request succeeds.',
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      await Promise.all(['studentClient', 'courseClient'].map((cb) => closeCircuitBreaker(cb)));
      await setChaos('enrollment-service', { misroute: true });
      ctx.step('enrollment-service now uses "student-servce" and "course-servce"', 'info');
      try {
        const enrollment = await createEnrollment(pair);
        ctx.step(
          describe(enrollment),
          expect(enrollment, (s) => s === 503),
          problemDetail(enrollment),
        );
      } finally {
        await resetChaos('enrollment-service');
        await Promise.all(['studentClient', 'courseClient'].map((cb) => closeCircuitBreaker(cb)));
      }
      ctx.step('Configuration fixed: back to "student-service" and "course-service"', 'info');
      const fixed = await createEnrollment(pair);
      ctx.step(describe(fixed), expect(fixed, is2xx), 'Same request, now successful');
      await removeEnrollment(fixed);
    },
  },
  {
    id: 'database',
    concept: 'Failure 5: external dependency down (database)',
    title: 'MySQL stops, then comes back',
    summary:
      "The browser cannot stop a container: run the first command, start watching, then run the second one. The page follows course-service's health (it includes the database).",
    expected:
      'Health goes DOWN while MySQL is stopped, then back UP by itself after MySQL restarts (the connection pool reconnects; no service restart).',
    manual: {
      note: 'Type these in a terminal in backend/ while the page is watching:',
      commands: ['docker compose stop mysql', 'docker compose start mysql'],
    },
    async run(ctx) {
      ctx.step('Watching course-service health for up to 3 minutes…', 'info');
      const recovered = await watchHealth(
        ctx,
        'course-service',
        'course-service health (database included)',
        (seenDown, up) => seenDown && up,
        180,
      );
      ctx.step(
        recovered
          ? `Recovered on its own after the database came back (${ctx.elapsed()})`
          : 'Stopped watching',
        recovered ? 'ok' : 'warn',
      );
    },
  },
  {
    id: 'circuitbreaker',
    concept: 'Resilience4j CircuitBreaker',
    title: 'Circuit breaker: CLOSED → OPEN → HALF_OPEN → CLOSED',
    summary:
      'course-service fails every call. After ≥ 50 % failures over at least 5 calls the breaker opens: calls fail at once without reaching course-service. After 10 s it lets 3 trial calls through.',
    expected:
      'The state goes OPEN, the failing calls get much faster, then HALF_OPEN after 10 s, then CLOSED once course-service is healthy again.',
    async run(ctx) {
      const pair = await pairOrFail(ctx);
      if (pair === null) {
        return;
      }
      const timeline: { at: string; label: string; tone: Tone }[] = [];
      const record = async (label: string) => {
        const state = await circuitBreakerState('courseClient');
        timeline.push({
          at: ctx.elapsed(),
          label: `${label} → ${state}`,
          tone: state === 'CLOSED' ? 'ok' : state === 'OPEN' ? 'fail' : 'warn',
        });
        ctx.visual({
          kind: 'timeline',
          title: 'courseClient circuit breaker',
          items: [...timeline],
        });
        return state;
      };
      await closeCircuitBreaker('courseClient');
      await record('Start');
      await setChaos('course-service', { mode: 'ERROR' });
      ctx.step('course-service now answers 500 to every call', 'info');
      try {
        for (let i = 1; i <= 4 && !ctx.stopped(); i++) {
          const enrollment = await createEnrollment(pair);
          await record(`Call ${i}: ${enrollment.status} in ${enrollment.ms} ms`);
        }
      } finally {
        await resetChaos('course-service');
      }
      ctx.step('course-service healthy again; waiting for HALF_OPEN (10 s in OPEN)…', 'info');
      for (let i = 0; i < 15 && !ctx.stopped(); i++) {
        await ctx.sleep(1000);
        if ((await circuitBreakerState('courseClient')) === 'HALF_OPEN') {
          break;
        }
      }
      await record('After the wait');
      for (let i = 1; i <= 3 && !ctx.stopped(); i++) {
        const enrollment = await createEnrollment(pair);
        await record(`Trial call ${i}: ${enrollment.status}`);
        await removeEnrollment(enrollment);
      }
      const final = await circuitBreakerState('courseClient');
      ctx.step(`Final state: ${final}`, final === 'CLOSED' ? 'ok' : 'warn');
    },
  },
  {
    id: 'recovery',
    concept: 'Recovery after a crash',
    title: 'course-service crashes and comes back on its own',
    summary:
      "Asks course-service to kill its own JVM (exit code 1), like a crash. Docker's restart policy (unless-stopped) restarts the container; it registers again in Eureka and the gateway routes to it.",
    expected:
      'Health goes from UP to unreachable, then back to UP without anyone touching it (usually under a minute).',
    async run(ctx) {
      const crash = await call('POST', svc('course-service', '/chaos/crash'));
      ctx.step(
        describe(crash),
        expect(crash, (s) => s === 202),
        'JVM exits with code 1 in 300 ms',
      );
      const recovered = await watchHealth(
        ctx,
        'course-service',
        'course-service after the crash',
        (seenDown, up) => seenDown && up,
        240,
      );
      ctx.step(
        recovered
          ? `Back online on its own in ${ctx.elapsed()}`
          : 'Not back yet: check docker compose ps',
        recovered ? 'ok' : 'fail',
      );
    },
  },
  {
    id: 'cqrs',
    concept: 'CQRS with Axon',
    title: 'Command → event → projection → query',
    summary:
      'POST /cqrs/courses sends a CreateCourseCommand to the CourseAggregate; the CourseCreatedEvent is stored in Axon Server; the projection (@EventHandler) writes the read model; GET runs a @QueryHandler.',
    expected:
      'The command answers 202 with an id; the query finds the course (eventual consistency: it may take a moment).',
    async run(ctx) {
      const command = await call('POST', '/cqrs/courses', {
        code: `CQ-${Date.now()}`,
        name: 'CQRS course (scenario)',
        credit: 3,
        description: 'Created by the CQRS scenario',
      });
      const id = (command.json as { courseId?: string } | null)?.courseId ?? '';
      ctx.step(
        describe(command),
        expect(command, (s) => s === 202),
        `Aggregate id: ${id || '?'}`,
      );
      if (!is2xx(command.status) || !id) {
        return;
      }
      for (let i = 0; i < 10 && !ctx.stopped(); i++) {
        const query = await call('GET', `/cqrs/courses/${id}`);
        if (is2xx(query.status) && query.json) {
          ctx.step(describe(query), 'ok', `Read model: ${JSON.stringify(query.json)}`);
          ctx.step(
            `Projection updated within ${ctx.elapsed()}`,
            'info',
            'Event visible in the Axon Server dashboard (:8024)',
          );
          return;
        }
        await ctx.sleep(300);
      }
      ctx.step('The projection did not return the course', 'fail');
    },
  },
];
