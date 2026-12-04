# Live demo guide

How to run the validation on the PC, and where each concept lives in the code. During the
validation the professor asks "show me X": each section below gives the screen to open and,
for code questions, the folder to show (a tour of the repo is enough, not file by file).
Every command used to build, test, run and check the project is in `docs/COMMANDS.md`, in the
order it is used: open it when asked how the project was built or tested.

## 1. Before the demo (about 5 minutes)

Works without Wi-Fi once the images are built (README, "Fonctionner sans internet"): start
with `docker compose up -d`, **never `--build`** during the demo, because rebuilding needs internet.

```powershell
cd backend
docker compose up -d            # whole stack (13 containers), already built
docker compose restart axon-server   # restarts its 12-hour unregistered trial (see section 4)
docker compose ps               # wait until the services show "healthy"
```

Open these tabs in the browser:

| Tab | URL |
|---|---|
| App (frontend) | http://localhost:4200 |
| Test scenarios | http://localhost:4200/scenarios |
| Eureka | http://localhost:8761 |
| Grafana dashboard | http://localhost:3000/d/sms-microservices/sms-microservices (admin / admin) |
| Zipkin | http://localhost:9411 |
| Prometheus targets | http://localhost:9090/targets |
| Axon Server | http://localhost:8024 |
| Swagger (one per service) | http://localhost:8081/swagger-ui/index.html, :8082, :8083 |
| Postman (desktop app) | import `backend/postman/sms-api.postman_collection.json` and `backend/postman/sms-local.postman_environment.example.json`, select the environment **Student Management - Local Dev (Example)** |
| GitHub repo, Jira board | (your links) |

On the scenarios page, click **Reset failures & breakers** once: the status bar must show every
service `UP` and both circuit breakers `CLOSED`.

## 2. "Show me ..." — where it is

| Asked | Show in the running system | Show in the code |
|---|---|---|
| **Architecture / microservices** | Eureka: 4 applications, 5 instances (STUDENT-SERVICE has 2; config-server does not register) | `backend/`: one folder per service, each with its own `pom.xml`, `Dockerfile`, database |
| **Config Server** | http://localhost:8888/enrollment-service/default | `backend/config-server/`, shared config in `backend/config-repo/*.yml` |
| **Eureka** | http://localhost:8761 | `backend/discovery-server/` |
| **API Gateway** | Every app call goes through `:8080` (frontend `/api` → gateway) | `backend/api-gateway/`, routes in `config-repo/api-gateway.yml` (`lb://...`) |
| **REST API** | Swagger UI on 8081 / 8082 / 8083; scenario 1 | `@RestController` classes in each service's `*/controllers/` package; errors as RFC 7807 in `backend/sms-platform/.../web/ApiExceptionHandler.java` (shared library) |
| **Postman** | Run `Gateway health`, `List students`, then a request of the *Resilience and load balancing* folder (every request goes through the gateway `:8080`) | `backend/postman/` (collection + example environment) |
| **Feign (synchronous calls)** | Scenario 2 | `enrollment-service/.../integration/` (`StudentClient`, `CourseClient` = `@FeignClient`); used by `enrollment/services/EnrollmentService.java` |
| **Load balancer** | Scenario 3 (bars split over student-1 / student-2); Eureka shows 2 instances | `lb://` in `config-repo/api-gateway.yml`; `@FeignClient(name = "student-service")`; Spring Cloud LoadBalancer comes with the Eureka client (no Ribbon: removed from Spring Cloud in 2020); second instance `student-service-2` in `backend/compose.yaml` |
| **Resilience4j Retry / CircuitBreaker / fallback** | Scenarios 5–10; status bar shows breaker states | `ResilientStudentClient`, `ResilientCourseClient` (`@Retry`, `@CircuitBreaker`, `fallbackMethod`); values in `config-repo/enrollment-service.yml`; tests in `enrollment-service/src/test/.../ResilienceTest.java` |
| **RateLimiter** | Scenario 4 (5 green, 7 red) | `api-gateway/.../ratelimit/GatewayRateLimitFilter.java`; values in `config-repo/api-gateway.yml` |
| **The 5 failure types** | Scenarios 5–9 | Failure switches: `backend/sms-platform/.../platform/chaos/` (`ChaosFilter`, `ChaosController`), one library used by the three services |
| **Recovery after a failure** | Scenario 11 (crash → back on its own), scenario 9 (database) | `restart: unless-stopped` in `compose.yaml`; short Eureka timings in `config-repo/application.yml` and `discovery-server` |
| **Micrometer / Prometheus** | Prometheus targets; `http://localhost:8081/actuator/prometheus` | `micrometer-registry-prometheus` in every service `pom.xml`; actuator exposure in `config-repo/application.yml`; scrape config `backend/observability/prometheus.yml` |
| **Grafana** | Dashboard "Student management microservices" (HTTP rate, latency, status codes, circuit breaker) | `backend/observability/grafana/` (provisioned datasource + dashboard JSON) |
| **Zipkin tracing** | Create an enrollment, then Zipkin → Find traces → `api-gateway` → one trace with gateway → enrollment → student/course spans | `spring-boot-starter-zipkin` in the poms; sampling 1.0 in `config-repo/application.yml` |
| **CQRS / Axon / the aggregate** | Scenario 12, then Axon Server :8024 → Search events | `course-service/.../cqrs/`: `model/CourseAggregate.java` (`@Aggregate`, `@CommandHandler`, `@EventSourcingHandler`), `model/CourseProjection.java` (`@EventHandler` + `@QueryHandler`), `commands/`, `events/`, `queries/`, `api/CourseCommandController.java`; aggregate tests in `CourseAggregateTest.java` (Axon `AggregateTestFixture`) |
| **One database per service** | In `backend/`: `'SHOW DATABASES;' \| docker compose exec -T mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot'` (no password to type: it uses the container's own) | `backend/mysql/init/01-databases.sql`: 3 schemas, 3 users |
| **Frontend (excellence)** | http://localhost:4200: CRUD on departments, students, courses and enrollments, search box and filters on every list | `frontend/src/app/features/` |
| **Tests / scenario page (excellence)** | http://localhost:4200/scenarios | `frontend/src/app/features/scenarios/`; backend tests: `backend/*/src/test/` |
| **SonarQube (excellence)** | Local SonarQube (no SonarCloud): `docker compose --profile sonar up -d sonarqube`, then http://localhost:9000 (last analysis kept in the volume; start it only after the scenarios, or stop the stack) | `sonar-project.properties`, `.github/workflows/ci.yml` |
| **Git** | GitHub repo: branches, PRs, commit history, Actions tab (CI) | `.github/workflows/ci.yml` |
| **Jira** | Kanban board | tickets list in `docs/jira-tickets.csv` |

## 3. Suggested order (10–15 minutes)

1. Eureka (services registered, 2 student instances) → architecture in one sentence.
2. Frontend: list enrollments, search + filter by status, open a student, create a course, enroll a student in it.
3. Scenarios page, in order: 1 CRUD, 2 Feign, 3 load balancing, 4 rate limiter.
4. Failures (all on course-service): 5 unavailable, 6 latency (about 15 s, talk meanwhile), 7 bad response, 8 misconfiguration.
5. 10 circuit breaker; while it waits, open Grafana → "Circuit breaker state" panel.
6. 11 crash and recovery; while it restarts, show Eureka losing and regaining COURSE-SERVICE.
7. 9 database down: type the two commands shown on the card. While MySQL is stopped, `Invoke-WebRequest http://localhost:8080/courses` answers 503 "The database is temporarily unavailable" (not 500).
8. 12 CQRS → Axon Server events.
9. Zipkin trace of an enrollment creation; Prometheus targets; Swagger, then the same calls in Postman.
10. Code tour (table above), `docs/COMMANDS.md`, GitHub, Jira, SonarQube.

## 4. If something goes wrong

| Symptom | Fix |
|---|---|
| A service is not `UP` | `docker compose ps`, then `docker compose logs --tail 100 <service>`; `docker compose restart <service>` |
| A failure switch stayed on | Scenarios page → **Reset failures & breakers** |
| Load-balancing bars show one instance only | `docker compose ps student-service-2`; wait ~15 s after it starts (Eureka refresh) |
| Circuit breaker stays OPEN | Reset button (forces CLOSED) |
| Scenario 4 shows fewer than 5 green | Another tab is calling `/courses` at the same time; run it again |
| Scenario 4 shows more than 5 green (e.g. 9 / 3) | The gateway has just started and is still slow: the 12 calls spread over two 1-second windows. Run it again (seen 2026-12-04 right after `up --build`: 9 / 3, then 5 / 7) |
| Scenario 12 (CQRS) fails, course-service logs `no connection to AxonServer` | The current `axoniq/axonserver` image runs unregistered for 12 hours, then stops. Run `docker compose restart axon-server` before the demo (and if the stack has been up for hours) |
| PC slow, swapping | See `docs/MEMORY.md`: close what the demo does not need, or `docker compose stop student-service-2` outside scenario 3 |
