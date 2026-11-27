# student-management-microservices

Spring Cloud microservices version of a Student Management application: config server, service discovery,
API gateway, three business services (one with CQRS on Axon Framework), resilience with Resilience4j,
client-side load balancing, and observability with Micrometer / Prometheus / Grafana / Zipkin.

It is a port of a Spring Boot monolith ([`yassine140903/StudentManagement`](https://github.com/yassine140903/StudentManagement),
branch `yassine`) and is built milestone by milestone (M0 scaffold to M8 packaging and demo).

> **Status: M1 (platform).** `config-server`, `discovery-server` and `api-gateway` run and are tested; the three
> business services are still empty modules (M2 to M4). Sections marked *(Mx)* are filled in when that milestone lands.

## Architecture

```
            Postman / Swagger
                   |
             api-gateway :8080 ---- Zipkin :9411
                   |  (lb:// routes via Eureka)
   +---------------+-----------------+
student-service  course-service   enrollment-service
 :8081 (+:8091)   :8082 (CQRS)     :8083 --Feign--> student, course
   |                |   ^             |
student_db      course_db  Axon Server  enrollment_db
                          :8024/:8124
config-server :8888 (Git: config-repo/)      discovery-server :8761
Prometheus :9090 -> Grafana :3000
```

A Mermaid diagram replaces this sketch in M8.

## Modules and ports

| Module | Port | Role |
|---|---|---|
| `config-server` | 8888 | Centralized configuration from `config-repo/` (Git or local disk) |
| `discovery-server` | 8761 | Eureka registry |
| `api-gateway` | 8080 | Spring Cloud Gateway, `lb://` routes, correlation id |
| `student-service` | 8081 (+8091) | Students and departments *(M2)* |
| `course-service` | 8082 | Courses, CQRS with Axon Framework *(M3)* |
| `enrollment-service` | 8083 | Enrollments, OpenFeign + Resilience4j *(M4, M5)* |

Infrastructure (Docker Compose):

| Container | Port(s) | Profile |
|---|---|---|
| MySQL 8.4 (`student_db`, `course_db`, `enrollment_db`, one user each) | 3307 | `core` |
| Axon Server | 8024 (dashboard), 8124 (gRPC) | `core` |
| Zipkin | 9411 | `obs` |
| Prometheus | 9090 | `obs` |
| Grafana | 3000 | `obs` |

## Tech stack

Java 17 · Spring Boot 3.5.16 · Spring Cloud 2025.0.3 · Axon Framework 4.13.2 (`axon-bom` 4.13.3) ·
Resilience4j 2.2.0 (managed by Spring Cloud) · springdoc-openapi 2.10.1 · MySQL 8.4 · Maven 3.9 (wrapper).

## Running locally (Windows, PowerShell)

Prerequisites: JDK 17 or newer, Docker Desktop (WSL2 backend).

```powershell
Copy-Item .env.example .env      # then edit .env and set every password
.\mvnw.cmd verify                 # build and test all modules
docker compose --profile core up -d
.\scripts\start-all.ps1           # starts core containers, then every built service in order
.\scripts\stop-all.ps1 -Docker    # stops services and containers (data volumes are kept)
```

To run only the platform (M1 needs no Docker):

```powershell
.\mvnw.cmd verify
.\scripts\start-all.ps1 -SkipDocker -Only config-server,discovery-server,api-gateway
```

Eureka dashboard: <http://localhost:8761>. Gateway routes: <http://localhost:8080/actuator/gateway/routes>.

Until the business services exist (M2 to M4) a request such as `curl.exe -i http://localhost:8080/api/students`
answers **503 Service Unavailable**: the route matches, but Eureka has no `student-service` instance to send it to.
This is expected. The response still carries an `X-Correlation-Id` header.

Business services run on the host JVM with capped heaps; only infrastructure runs in Docker.
The reasoning and the memory budget for a 16 GB machine are in [`docs/MEMORY.md`](docs/MEMORY.md).
Every command used to build and verify each milestone is in [`docs/COMMANDS.md`](docs/COMMANDS.md).

## Configuration

Every service except `config-server` and `discovery-server` fetches its settings from `config-server` at startup
(`spring.config.import: configserver:...`, not optional, so start `config-server` first). The files live in
[`config-repo/`](config-repo): `application.yml` is shared by all clients, `<service-name>.yml` is specific to one.

`config-server` has two backends:

| Backend | How to start | Use it for |
|---|---|---|
| `native` | `.\scripts\start-all.ps1` (default) | Everyday development: reads `config-repo/` from disk, so an edit is served immediately, with no commit, and it works offline. |
| Git | `.\scripts\start-all.ps1 -ConfigSource git` | The demo: clones the repository and serves the committed files, as in the course TP. |

The Git backend reads these environment variables (set them in the same PowerShell session before starting):

| Variable | Default | Meaning |
|---|---|---|
| `CONFIG_GIT_URI` | `https://github.com/yassine140903/student-management-microservices.git` | Repository to clone. A local path such as `file:///C:/path/to/repo` also works. |
| `CONFIG_GIT_LABEL` | `main` | Branch, tag or commit to serve. Only committed files are visible. |
| `CONFIG_GIT_USERNAME` | empty | GitHub username, needed because the repository is private. Put it in `.env`. |
| `CONFIG_GIT_PASSWORD` | empty | A fine-grained personal access token limited to this repository with read-only *Contents* permission. Put it in `.env`, never in a committed file. |

Without a token, the Git backend fails on the GitHub URI with `Authentication is required but no CredentialsProvider
has been registered` and the config server does not become healthy. A `file://` URI needs no token.
Values in `.env` override variables set in the session, because `start-all.ps1` loads `.env` last.

Other variables: `CONFIG_SERVER_URL` (where clients find the config server, default `http://localhost:8888`) and
`EUREKA_URL` (default `http://localhost:8761/eureka/`).

**Changing configuration while services run.** The gateway exposes `POST /actuator/refresh`:

```powershell
curl.exe -s -X POST http://localhost:8080/actuator/refresh
```

It re-reads the config and rebuilds the routes without a restart; check the result at `/actuator/gateway/routes`.
Settings that are read once at startup (for example `server.port`) need a restart of that service:
`.\scripts\stop-all.ps1 -Only api-gateway` then `.\scripts\start-all.ps1 -SkipDocker -Only api-gateway`.
With the Git backend, commit the change first. There is no Spring Cloud Bus: each service is refreshed separately.

**Eureka timings are tuned for development.** Instances renew their lease every 5 s and expire after 15 s, the server
evicts every 5 s, and self-preservation is off. The run scripts force-kill processes, which never deregister, so a
dead instance has to disappear quickly. Do not copy these values to production.

## Design decisions

*(Expanded in M8.)*

- **Database per service** is one MySQL container with one schema and one user per service; each user can
  only access its own schema.
- **Department lives in student-service**, no separate service.
- **CQRS on course-service**, events in Axon Server, read model in MySQL.
- **Load balancing is Spring Cloud LoadBalancer**, not Ribbon, which was removed from Spring Cloud in 2020.0.

## Deviations from the course TPs

*(Filled in as milestones land: Ribbon → Spring Cloud LoadBalancer, CQRS projection with `@EventHandler`, ...)*
