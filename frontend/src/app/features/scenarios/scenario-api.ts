import { environment } from '../../../environments/environment';

/** Result of one HTTP call made by a scenario: status, duration and the useful response headers. */
export interface CallResult {
  method: string;
  path: string;
  /** HTTP status, or 0 when the request never got an answer (network error / timeout). */
  status: number;
  ok: boolean;
  ms: number;
  text: string;
  json: unknown;
  /** `X-Instance-Id` set by the business services: which instance answered. */
  instance: string | null;
}

/** Business services that can be reached through the gateway's `/svc/<name>/...` technical routes. */
export type ServiceName = 'course-service' | 'student-service' | 'enrollment-service';

export type ChaosMode = 'NONE' | 'LATENCY' | 'ERROR' | 'BAD_RESPONSE' | 'UNAVAILABLE';

export interface ChaosSnapshot {
  mode: ChaosMode;
  delayMs: number;
  misroute: boolean;
}

/**
 * Calls the API through the gateway with `fetch` rather than `HttpClient`: scenarios expect errors
 * (429, 503...) and must not trigger the app's global error notifications; they also need raw
 * status, timing and headers.
 */
export async function call(
  method: string,
  path: string,
  body?: unknown,
  timeoutMs = 60_000,
): Promise<CallResult> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const start = performance.now();
  try {
    const response = await fetch(`${environment.apiUrl}${path}`, {
      method,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
      cache: 'no-store',
    });
    const text = await response.text();
    let json: unknown = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    return {
      method,
      path,
      status: response.status,
      ok: response.ok,
      ms: Math.round(performance.now() - start),
      text,
      json,
      instance: response.headers.get('X-Instance-Id'),
    };
  } catch (error) {
    return {
      method,
      path,
      status: 0,
      ok: false,
      ms: Math.round(performance.now() - start),
      text: error instanceof Error ? error.message : String(error),
      json: null,
      instance: null,
    };
  } finally {
    clearTimeout(timer);
  }
}

export const svc = (service: ServiceName, path: string) => `/svc/${service}${path}`;

export function setChaos(service: ServiceName, chaos: Partial<ChaosSnapshot>): Promise<CallResult> {
  return call('PUT', svc(service, '/chaos'), {
    mode: chaos.mode ?? 'NONE',
    delayMs: chaos.delayMs ?? 0,
    misroute: chaos.misroute ?? false,
  });
}

export function resetChaos(service: ServiceName): Promise<CallResult> {
  return call('DELETE', svc(service, '/chaos'));
}

/** Forces an enrollment-service circuit breaker back to CLOSED (Resilience4j actuator write operation). */
export function closeCircuitBreaker(name: string): Promise<CallResult> {
  return call('POST', svc('enrollment-service', `/actuator/circuitbreakers/${name}`), {
    updateState: 'CLOSE',
  });
}

export async function circuitBreakerState(name: string): Promise<string> {
  const result = await call('GET', svc('enrollment-service', '/actuator/circuitbreakers'));
  const breakers = (result.json as { circuitBreakers?: Record<string, { state?: string }> } | null)
    ?.circuitBreakers;
  return breakers?.[name]?.state ?? (result.ok ? 'not used yet' : 'unknown');
}

/** A student and a course to enroll: ids, and labels for the steps. */
export interface Pair {
  studentId: number;
  courseId: number;
  student: string;
  course: string;
}

/**
 * A student and a course with no ACTIVE enrollment between them, so creating one never hits the
 * "already enrolled" 409. Call it while course-service and student-service are healthy.
 */
export async function freePair(): Promise<Pair | null> {
  const [students, courses] = await Promise.all([
    call('GET', '/students'),
    call('GET', '/courses'),
  ]);
  const studentRows = Array.isArray(students.json)
    ? (students.json as { idStudent: number; firstName: string; lastName: string }[])
    : [];
  const courseRows = Array.isArray(courses.json)
    ? (courses.json as { idCourse: number; code: string }[])
    : [];
  for (const student of studentRows) {
    const taken = await call('GET', `/enrollments?studentId=${student.idStudent}`);
    const active = new Set(
      (Array.isArray(taken.json) ? (taken.json as { courseId: number; status: string }[]) : [])
        .filter((e) => e.status === 'ACTIVE')
        .map((e) => e.courseId),
    );
    const course = courseRows.find((c) => !active.has(c.idCourse));
    if (course) {
      return {
        studentId: student.idStudent,
        courseId: course.idCourse,
        student: `${student.firstName} ${student.lastName}`,
        course: course.code,
      };
    }
  }
  return null;
}

/** POST /enrollments: enrollment-service checks the student and the course through Feign. */
export function createEnrollment(pair: Pair): Promise<CallResult> {
  return call('POST', '/enrollments', { studentId: pair.studentId, courseId: pair.courseId });
}

/**
 * Deletes an enrollment a scenario created, so scenario data does not pile up. A burst of creations
 * and deletions can exceed the gateway's 5 requests per second on `/enrollments`: on 429 it waits for
 * the limiter to refresh and tries again.
 */
export async function removeEnrollment(result: CallResult): Promise<void> {
  const id = (result.json as { idEnrollment?: number } | null)?.idEnrollment;
  if (!id) {
    return;
  }
  for (let attempt = 0; attempt < 3; attempt++) {
    const deleted = await call('DELETE', `/enrollments/${id}`);
    if (deleted.status !== 429) {
      return;
    }
    await sleep(1100);
  }
}

export const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

export function describe(result: CallResult): string {
  const status = result.status === 0 ? 'no answer' : String(result.status);
  return `${result.method} ${result.path} → ${status} (${result.ms} ms)`;
}

/** `detail` of an RFC 7807 problem body, or the first characters of the body. */
export function problemDetail(result: CallResult): string {
  const detail = (result.json as { detail?: string } | null)?.detail;
  return detail ?? result.text.slice(0, 160);
}
