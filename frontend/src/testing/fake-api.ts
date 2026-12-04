/**
 * In-memory stand-in for the API gateway, used by the frontend tests. It answers `fetch` like the real
 * backend: CRUD on departments, students, courses and enrollments with the same status codes and
 * RFC 7807 bodies, plus the technical routes the scenario page uses (/svc/<service>/..., /cqrs, actuator).
 *
 * Test code only: not part of the application bundle.
 */
import { vi } from 'vitest';

type Mode = 'NONE' | 'LATENCY' | 'ERROR' | 'BAD_RESPONSE' | 'UNAVAILABLE';

interface Reply {
  status: number;
  body?: unknown;
  text?: string;
  instance?: string;
  /** Simulated duration, added to the fake clock. */
  ms?: number;
}

interface Request {
  method: string;
  path: string;
  query: URLSearchParams;
  body: Record<string, unknown> | null;
}

export interface FakeDepartment {
  idDepartment: number;
  name: string;
  location: string | null;
  phone: string | null;
  head: string | null;
}

export interface FakeStudent {
  idStudent: number;
  firstName: string;
  lastName: string;
  email: string;
  phone: string | null;
  dateOfBirth: string | null;
  address: string | null;
  departmentId: number | null;
}

export interface FakeCourse {
  idCourse: number;
  code: string;
  name: string;
  credit: number;
  description: string | null;
}

export interface FakeEnrollment {
  idEnrollment: number;
  enrollmentDate: string;
  grade: number | null;
  status: string;
  studentId: number;
  courseId: number;
}

const SERVICES = ['course-service', 'student-service', 'enrollment-service'] as const;
const BASE_TIME = Date.UTC(2026, 11, 4, 9, 0, 0);

const problem = (status: number, detail: string, extra: Record<string, unknown> = {}): Reply => ({
  status,
  body: { status, title: TITLES[status] ?? 'Error', detail, ...extra },
});

const TITLES: Record<number, string> = {
  400: 'Bad Request',
  404: 'Not Found',
  409: 'Conflict',
  429: 'Too Many Requests',
  500: 'Internal Server Error',
  503: 'Service Unavailable',
};

export class FakeApi {
  departments: FakeDepartment[] = [
    { idDepartment: 1, name: 'Informatique', location: 'Bloc A', phone: null, head: 'Dr Ben Ali' },
    { idDepartment: 2, name: 'Mathematiques', location: null, phone: '71 000 000', head: null },
  ];
  students: FakeStudent[] = [
    {
      idStudent: 1,
      firstName: 'Amira',
      lastName: 'Trabelsi',
      email: 'amira@example.test',
      phone: '20 000 000',
      dateOfBirth: '2003-05-14',
      address: 'Tunis',
      departmentId: 1,
    },
    {
      idStudent: 2,
      firstName: 'Karim',
      lastName: 'Haddad',
      email: 'karim@example.test',
      phone: null,
      dateOfBirth: null,
      address: null,
      departmentId: null,
    },
  ];
  courses: FakeCourse[] = [
    { idCourse: 1, code: 'GL501', name: 'Architecture', credit: 3, description: 'Microservices' },
    { idCourse: 2, code: 'MA402', name: 'Statistics', credit: 5, description: null },
    { idCourse: 3, code: 'PR900', name: 'Project', credit: 8, description: null },
  ];
  enrollments: FakeEnrollment[] = [
    {
      idEnrollment: 1,
      enrollmentDate: '2026-09-15',
      grade: 14.5,
      status: 'COMPLETED',
      studentId: 1,
      courseId: 1,
    },
    {
      idEnrollment: 2,
      enrollmentDate: '2026-10-01',
      grade: null,
      status: 'ACTIVE',
      studentId: 2,
      courseId: 2,
    },
  ];

  /** Failure switch of each service (`/svc/<service>/chaos`). */
  readonly chaos = new Map<string, { mode: Mode; delayMs: number; misroute: boolean }>();
  /** Circuit breakers of enrollment-service. */
  readonly breakers = new Map<string, string>([
    ['courseClient', 'CLOSED'],
    ['studentClient', 'CLOSED'],
  ]);
  /** Health answers to give, in order, per service; then `UP`. `NO ANSWER` makes fetch fail. */
  readonly healthScript = new Map<string, string[]>();
  /** Every request received, for assertions. */
  readonly requests: Request[] = [];
  /** Answers 429 to the next N deletions of an enrollment. */
  limitNextEnrollmentDeletes = 0;
  /** Answers this status to every call whose path starts with the key (for error tests). */
  readonly failPaths = new Map<string, number>();
  /** Requests per rate-limiter window on /courses (reset by `advance`); on with `useFakeClock`. */
  private courseCalls = 0;
  private rateLimited = false;
  private failures = 0;
  private trials = 0;
  private lbTurn = 0;
  private nextId = 100;
  private readonly cqrsViews = new Map<string, { reads: number; view: unknown }>();
  /** Fake time in ms, used for `performance.now()` and `Date.now()` once `useFakeClock` ran. */
  clock = 0;

  /** Routes `fetch` to this fake. */
  install(): this {
    vi.stubGlobal('fetch', (input: RequestInfo | URL, init?: RequestInit) =>
      this.fetch(input, init),
    );
    SERVICES.forEach((s) => this.chaos.set(s, { mode: 'NONE', delayMs: 0, misroute: false }));
    return this;
  }

  /** Makes scenario timings deterministic: time only moves when a request or a sleep says so. */
  useFakeClock(): this {
    vi.spyOn(performance, 'now').mockImplementation(() => this.clock);
    vi.spyOn(Date, 'now').mockImplementation(() => BASE_TIME + this.clock);
    this.rateLimited = true;
    return this;
  }

  /** Moves the fake time forward (a scenario's sleep); a new rate-limiter window starts. */
  advance(ms: number): void {
    this.clock += ms;
    this.courseCalls = 0;
  }

  async fetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
    const raw = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
    const url = new URL(raw, 'http://localhost');
    const method = (
      init?.method ?? (input instanceof Request ? input.method : 'GET')
    ).toUpperCase();
    const text = typeof init?.body === 'string' ? init.body : null;
    const request: Request = {
      method,
      path: url.pathname.replace(/^\/api/, ''),
      query: url.searchParams,
      body: text ? (JSON.parse(text) as Record<string, unknown>) : null,
    };
    this.requests.push(request);
    const reply = this.route(request);
    if (reply === 'NO ANSWER') {
      throw new TypeError('Failed to fetch');
    }
    this.clock += reply.ms ?? 5;
    const headers = new Headers();
    if (reply.instance) {
      headers.set('X-Instance-Id', reply.instance);
    }
    if (reply.text !== undefined) {
      headers.set('Content-Type', 'application/json');
      return new Response(reply.text, { status: reply.status, headers });
    }
    if (reply.body === undefined || reply.status === 204) {
      return new Response(null, { status: reply.status, headers });
    }
    headers.set(
      'Content-Type',
      reply.status >= 400 ? 'application/problem+json' : 'application/json',
    );
    return new Response(JSON.stringify(reply.body), { status: reply.status, headers });
  }

  private route(req: Request): Reply | 'NO ANSWER' {
    for (const [prefix, status] of this.failPaths) {
      if (req.path.startsWith(prefix)) {
        return problem(status, `Simulated ${status} on ${prefix}`);
      }
    }
    const parts = req.path.split('/').filter(Boolean);
    switch (parts[0]) {
      case 'svc':
        return this.technical(parts[1], `/${parts.slice(2).join('/')}`, req);
      case 'actuator':
        return { status: 200, body: { status: 'UP' } };
      case 'cqrs':
        return this.cqrs(req, parts[2]);
      case 'departments':
        return this.departmentsRoute(req, parts[1]);
      case 'students':
        return this.studentsRoute(req, parts[1]);
      case 'courses':
        return this.coursesRoute(req, parts[1]);
      case 'enrollments':
        return this.enrollmentsRoute(req, parts[1], parts[2]);
      default:
        return problem(404, `No route for ${req.path}`);
    }
  }

  // ---- departments ------------------------------------------------------------------------------

  private departmentsRoute(req: Request, id?: string): Reply {
    if (!id) {
      if (req.method === 'GET') {
        return { status: 200, body: this.departments, instance: this.studentInstance() };
      }
      return this.saveDepartment(req.body ?? {}, null);
    }
    const department = this.departments.find((d) => d.idDepartment === Number(id));
    if (!department) {
      return problem(404, `Department ${id} not found`);
    }
    if (req.method === 'GET') {
      return { status: 200, body: department, instance: this.studentInstance() };
    }
    if (req.method === 'PUT') {
      return this.saveDepartment(req.body ?? {}, department);
    }
    if (this.students.some((s) => s.departmentId === department.idDepartment)) {
      return problem(409, `Department ${id} still has students`);
    }
    this.departments = this.departments.filter((d) => d !== department);
    return { status: 204 };
  }

  private saveDepartment(body: Record<string, unknown>, existing: FakeDepartment | null): Reply {
    const name = String(body['name'] ?? '').trim();
    if (!name) {
      return problem(400, 'Invalid request content: name', {
        errors: { name: 'must not be blank' },
      });
    }
    const clash = this.departments.find(
      (d) => d !== existing && d.name.toLowerCase() === name.toLowerCase(),
    );
    if (clash) {
      return problem(409, `A department named ${name} already exists`);
    }
    const department: FakeDepartment = {
      idDepartment: existing?.idDepartment ?? this.nextId++,
      name,
      location: (body['location'] as string | null) ?? null,
      phone: (body['phone'] as string | null) ?? null,
      head: (body['head'] as string | null) ?? null,
    };
    this.departments = existing
      ? this.departments.map((d) => (d === existing ? department : d))
      : [...this.departments, department];
    return { status: existing ? 200 : 201, body: department };
  }

  // ---- students ---------------------------------------------------------------------------------

  private studentView(student: FakeStudent) {
    const department = this.departments.find((d) => d.idDepartment === student.departmentId);
    return { ...student, departmentName: department?.name ?? null };
  }

  private studentsRoute(req: Request, id?: string): Reply {
    if (!id) {
      if (req.method === 'GET') {
        const departmentId = req.query.get('departmentId');
        const rows = departmentId
          ? this.students.filter((s) => s.departmentId === Number(departmentId))
          : this.students;
        return { status: 200, body: rows.map((s) => this.studentView(s)) };
      }
      return this.saveStudent(req.body ?? {}, null);
    }
    const student = this.students.find((s) => s.idStudent === Number(id));
    if (!student) {
      return problem(404, `Student ${id} not found`);
    }
    if (req.method === 'GET') {
      return { status: 200, body: this.studentView(student) };
    }
    if (req.method === 'PUT') {
      return this.saveStudent(req.body ?? {}, student);
    }
    this.students = this.students.filter((s) => s !== student);
    return { status: 204 };
  }

  private saveStudent(body: Record<string, unknown>, existing: FakeStudent | null): Reply {
    const departmentId = (body['departmentId'] as number | null) ?? null;
    if (departmentId !== null && !this.departments.some((d) => d.idDepartment === departmentId)) {
      return problem(400, `Department ${departmentId} does not exist`);
    }
    const student: FakeStudent = {
      idStudent: existing?.idStudent ?? this.nextId++,
      firstName: String(body['firstName']),
      lastName: String(body['lastName']),
      email: String(body['email']),
      phone: (body['phone'] as string | null) ?? null,
      dateOfBirth: (body['dateOfBirth'] as string | null) ?? null,
      address: (body['address'] as string | null) ?? null,
      departmentId,
    };
    this.students = existing
      ? this.students.map((s) => (s === existing ? student : s))
      : [...this.students, student];
    return { status: existing ? 200 : 201, body: this.studentView(student) };
  }

  // ---- courses ----------------------------------------------------------------------------------

  private coursesRoute(req: Request, id?: string): Reply {
    const mode = this.chaos.get('course-service')?.mode ?? 'NONE';
    if (mode === 'BAD_RESPONSE') {
      return { status: 200, text: '{"chaos": "truncated payload' };
    }
    if (mode === 'UNAVAILABLE') {
      return problem(503, 'Chaos: simulated unavailable service');
    }
    if (!id) {
      if (req.method === 'GET') {
        if (this.rateLimited && ++this.courseCalls > 5) {
          return problem(429, 'Too many requests on api-courses');
        }
        return { status: 200, body: this.courses };
      }
      return this.saveCourse(req.body ?? {}, null);
    }
    const course = this.courses.find((c) => c.idCourse === Number(id));
    if (!course) {
      return problem(404, `Course ${id} not found`);
    }
    if (req.method === 'GET') {
      return { status: 200, body: course };
    }
    if (req.method === 'PUT') {
      return this.saveCourse(req.body ?? {}, course);
    }
    this.courses = this.courses.filter((c) => c !== course);
    return { status: 204 };
  }

  private saveCourse(body: Record<string, unknown>, existing: FakeCourse | null): Reply {
    const code = String(body['code'] ?? '')
      .trim()
      .toUpperCase();
    if (this.courses.some((c) => c !== existing && c.code === code)) {
      return problem(409, `A course with code ${code} already exists`);
    }
    const course: FakeCourse = {
      idCourse: existing?.idCourse ?? this.nextId++,
      code,
      name: String(body['name']),
      credit: Number(body['credit']),
      description: (body['description'] as string | null) ?? null,
    };
    this.courses = existing
      ? this.courses.map((c) => (c === existing ? course : c))
      : [...this.courses, course];
    return { status: existing ? 200 : 201, body: course };
  }

  // ---- enrollments ------------------------------------------------------------------------------

  private enrollmentView(e: FakeEnrollment) {
    const courseDown = (this.chaos.get('course-service')?.mode ?? 'NONE') !== 'NONE';
    const student = this.students.find((s) => s.idStudent === e.studentId);
    const course = courseDown ? undefined : this.courses.find((c) => c.idCourse === e.courseId);
    return {
      ...e,
      studentName: student ? `${student.firstName} ${student.lastName}` : null,
      courseCode: course?.code ?? null,
      courseName: course?.name ?? null,
      degraded: courseDown,
    };
  }

  private enrollmentsRoute(req: Request, id?: string, sub?: string): Reply {
    if (!id) {
      if (req.method === 'GET') {
        const studentId = req.query.get('studentId');
        const courseId = req.query.get('courseId');
        const rows = this.enrollments.filter(
          (e) =>
            (!studentId || e.studentId === Number(studentId)) &&
            (!courseId || e.courseId === Number(courseId)),
        );
        return { status: 200, body: rows.map((e) => this.enrollmentView(e)) };
      }
      return this.saveEnrollment(req.body ?? {}, null);
    }
    const enrollment = this.enrollments.find((e) => e.idEnrollment === Number(id));
    if (req.method === 'DELETE' && this.limitNextEnrollmentDeletes > 0) {
      this.limitNextEnrollmentDeletes--;
      return problem(429, 'Too many requests on api-enrollments');
    }
    if (!enrollment) {
      return problem(404, `Enrollment ${id} not found`);
    }
    if (req.method === 'GET' && sub === 'details') {
      const view = this.enrollmentView(enrollment);
      const student = this.students.find((s) => s.idStudent === enrollment.studentId);
      const course = this.courses.find((c) => c.idCourse === enrollment.courseId);
      return {
        status: 200,
        body: {
          ...enrollment,
          degraded: view.degraded,
          student: student ? this.studentView(student) : null,
          course: view.degraded ? null : (course ?? null),
        },
      };
    }
    if (req.method === 'GET') {
      return { status: 200, body: this.enrollmentView(enrollment) };
    }
    if (req.method === 'PUT') {
      return this.saveEnrollment(req.body ?? {}, enrollment);
    }
    this.enrollments = this.enrollments.filter((e) => e !== enrollment);
    return { status: 204 };
  }

  /** Mirrors EnrollmentService: both references are checked through "Feign", with retry and breaker. */
  private saveEnrollment(body: Record<string, unknown>, existing: FakeEnrollment | null): Reply {
    const studentId = Number(body['studentId']);
    const courseId = Number(body['courseId']);
    if (this.chaos.get('enrollment-service')?.misroute) {
      return { ...problem(503, 'student-service is temporarily unavailable'), ms: 978 };
    }
    const failure = this.courseFailure();
    if (failure) {
      return failure;
    }
    const student = this.students.find((s) => s.idStudent === studentId);
    const course = this.courses.find((c) => c.idCourse === courseId);
    if (!student) {
      return problem(404, `Student ${studentId} not found`);
    }
    if (!course) {
      return problem(404, `Course ${courseId} not found`);
    }
    const status = (body['status'] as string | null) ?? 'ACTIVE';
    const duplicate = this.enrollments.some(
      (e) =>
        e !== existing &&
        e.studentId === studentId &&
        e.courseId === courseId &&
        e.status === 'ACTIVE' &&
        status === 'ACTIVE',
    );
    if (duplicate) {
      return problem(409, `Student ${studentId} is already enrolled in course ${courseId}`);
    }
    if (this.breakers.get('courseClient') === 'HALF_OPEN' && ++this.trials >= 3) {
      this.breakers.set('courseClient', 'CLOSED');
    }
    const enrollment: FakeEnrollment = {
      idEnrollment: existing?.idEnrollment ?? this.nextId++,
      enrollmentDate: (body['enrollmentDate'] as string | null) ?? '2026-12-04',
      grade: (body['grade'] as number | null) ?? null,
      status,
      studentId,
      courseId,
    };
    this.enrollments = existing
      ? this.enrollments.map((e) => (e === existing ? enrollment : e))
      : [...this.enrollments, enrollment];
    return { status: existing ? 200 : 201, body: this.enrollmentView(enrollment) };
  }

  /** What a call to course-service gives under the current failure switch and breaker state. */
  private courseFailure(): Reply | null {
    const unavailable = (ms: number) => ({
      ...problem(503, 'course-service is temporarily unavailable', { service: 'course-service' }),
      ms,
    });
    if (this.breakers.get('courseClient') === 'OPEN') {
      return unavailable(8);
    }
    const mode = this.chaos.get('course-service')?.mode ?? 'NONE';
    if (mode === 'NONE') {
      return null;
    }
    if (mode === 'ERROR' && ++this.failures >= 2) {
      this.breakers.set('courseClient', 'OPEN');
    }
    return unavailable({ UNAVAILABLE: 957, LATENCY: 14_805, BAD_RESPONSE: 22, ERROR: 960 }[mode]);
  }

  // ---- technical routes -------------------------------------------------------------------------

  private technical(service: string, path: string, req: Request): Reply | 'NO ANSWER' {
    if (path === '/actuator/health') {
      const next = this.healthScript.get(service)?.shift() ?? 'UP';
      if (next === 'NO ANSWER') {
        return 'NO ANSWER';
      }
      return {
        status: next === 'UP' ? 200 : 503,
        body: { status: next },
        instance: `${service.split('-')[0]}-1:8081`,
      };
    }
    if (path === '/chaos/crash') {
      if (!this.healthScript.has(service)) {
        this.healthScript.set(service, ['NO ANSWER', 'NO ANSWER', 'UP']);
      }
      return { status: 202 };
    }
    if (path === '/chaos') {
      return this.chaosRoute(service, req);
    }
    if (path === '/lb/whoami') {
      const instance = this.studentInstance();
      return { status: 200, body: { service, instanceId: instance }, instance };
    }
    if (path.startsWith('/lb/student-calls')) {
      const n = Number(req.query.get('n') ?? 10);
      return {
        status: 200,
        body: { answeredBy: Array.from({ length: n }, () => this.studentInstance()) },
      };
    }
    if (path === '/actuator/circuitbreakers') {
      const courseDown = (this.chaos.get('course-service')?.mode ?? 'NONE') !== 'NONE';
      if (this.breakers.get('courseClient') === 'OPEN' && !courseDown) {
        this.breakers.set('courseClient', 'HALF_OPEN');
        this.trials = 0;
      }
      const circuitBreakers = Object.fromEntries(
        [...this.breakers].map(([name, state]) => [name, { state }]),
      );
      return { status: 200, body: { circuitBreakers } };
    }
    if (path.startsWith('/actuator/circuitbreakers/')) {
      this.breakers.set(path.split('/').pop() ?? '', 'CLOSED');
      this.failures = 0;
      return { status: 204 };
    }
    return problem(404, `No route for ${path}`);
  }

  private chaosRoute(service: string, req: Request): Reply {
    const state = this.chaos.get(service) ?? { mode: 'NONE', delayMs: 0, misroute: false };
    if (req.method === 'PUT') {
      const body = req.body ?? {};
      const next = {
        mode: (body['mode'] as Mode | null) ?? 'NONE',
        delayMs: Number(body['delayMs'] ?? 0),
        misroute: Boolean(body['misroute']),
      };
      this.chaos.set(service, next);
      return { status: 200, body: next };
    }
    if (req.method === 'DELETE') {
      const normal = { mode: 'NONE' as Mode, delayMs: 0, misroute: false };
      this.chaos.set(service, normal);
      return { status: 200, body: normal };
    }
    return { status: 200, body: state };
  }

  private cqrs(req: Request, id?: string): Reply {
    if (req.method === 'POST') {
      const courseId = `course-${this.nextId++}`;
      this.cqrsViews.set(courseId, { reads: 0, view: { courseId, ...req.body } });
      return { status: 202, body: { courseId } };
    }
    const entry = id ? this.cqrsViews.get(id) : undefined;
    // Eventual consistency: the projection is visible from the second read on.
    if (!entry || entry.reads++ === 0) {
      return problem(404, `Course ${id} not found`);
    }
    return { status: 200, body: entry.view };
  }

  private studentInstance(): string {
    return this.lbTurn++ % 2 === 0 ? 'student-1:8082' : 'student-2:8082';
  }
}
