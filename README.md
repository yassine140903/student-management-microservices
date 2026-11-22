# student-management-microservices

Spring Cloud microservices version of a Student Management application: config server, service discovery,
API gateway, three business services (one with CQRS on Axon Framework), resilience with Resilience4j,
client-side load balancing, and observability with Micrometer / Prometheus / Grafana / Zipkin.

It is a port of a Spring Boot monolith ([`yassine140903/StudentManagement`](https://github.com/yassine140903/StudentManagement),
branch `yassine`) and is built milestone by milestone (M0 scaffold to M8 packaging and demo).

> **Status: M0 (scaffold).** Modules exist and the build is green, but they contain no code yet.
> Sections marked *(Mx)* are filled in when that milestone lands.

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
| `config-server` | 8888 | Centralized configuration from `config-repo/` *(M1)* |
| `discovery-server` | 8761 | Eureka registry *(M1)* |
| `api-gateway` | 8080 | Spring Cloud Gateway, `lb://` routes *(M1)* |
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

Business services run on the host JVM with capped heaps; only infrastructure runs in Docker.
The reasoning and the memory budget for a 16 GB machine are in [`docs/MEMORY.md`](docs/MEMORY.md).
Every command used to build and verify each milestone is in [`docs/COMMANDS.md`](docs/COMMANDS.md).

## Design decisions

*(Expanded in M8.)*

- **Database per service** is one MySQL container with one schema and one user per service; each user can
  only access its own schema.
- **Department lives in student-service**, no separate service.
- **CQRS on course-service**, events in Axon Server, read model in MySQL.
- **Load balancing is Spring Cloud LoadBalancer**, not Ribbon, which was removed from Spring Cloud in 2020.0.

## Deviations from the course TPs

*(Filled in as milestones land: Ribbon → Spring Cloud LoadBalancer, CQRS projection with `@EventHandler`, ...)*
