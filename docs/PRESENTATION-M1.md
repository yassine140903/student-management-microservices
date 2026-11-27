# Milestone M1: the platform (config, discovery, gateway)

Presentation support for M1. It explains what was built, why, how it was tested, and how to demo it live.
All commands are PowerShell on Windows 11, run from the repository root. The full command log is in
[`COMMANDS.md`](COMMANDS.md); measured memory is in [`MEMORY.md`](MEMORY.md).

---

## 1. Where M1 fits

The project turns a Spring Boot monolith (Student Management) into Spring Cloud microservices, milestone by milestone:

| Milestone | Content | State |
|---|---|---|
| M0 | Maven multi-module scaffold, Docker Compose (MySQL + Axon Server), scripts | done |
| **M1** | **config-server, discovery-server (Eureka), api-gateway** | **done (this document)** |
| M2 | student-service (port of the monolith) | next |
| M3 | course-service with CQRS on Axon | |
| M4 | enrollment-service + OpenFeign | |
| M5 | Resilience4j + 5 failure scenarios | |
| M6 | Load balancing (2 instances) | |
| M7 | Prometheus, Grafana, Zipkin | |
| M8 | Docker images, CI, Postman, demo | |

M1 builds the **infrastructure every business service will depend on**. Business services do not exist yet;
the gateway already knows where they will live.

### Recap of M0 (the base M1 builds on)

- **One parent POM** (`pom.xml`) for six modules, with every version in one place:
  Spring Boot 3.5.16, Spring Cloud 2025.0.3, Axon BOM 4.13.3, springdoc 2.10.1, Java 17.
- **`docker-compose.yml` with profiles**: `core` = MySQL 8.4 (port 3307) + Axon Server (8024/8124),
  `obs` = Zipkin, Prometheus, Grafana. Memory caps on every container (16 GB machine).
- **One database per service**: an init script creates `student_db`, `course_db`, `enrollment_db` and one
  MySQL user per schema; a user cannot touch another schema (proved with `ERROR 1142 ... CREATE command denied`).
- **No secrets in Git**: passwords live in a git-ignored `.env`; only `.env.example` is committed.
- **Scripts**: `scripts/start-all.ps1` and `scripts/stop-all.ps1` start/stop everything in the right order.

---

## 2. Architecture after M1

```mermaid
flowchart TB
    client["Client (curl, Postman, browser)"]
    gw["api-gateway :8080<br/>routes lb://service<br/>X-Correlation-Id filter, CORS"]
    eureka["discovery-server :8761<br/>Eureka registry"]
    config["config-server :8888<br/>serves config-repo/"]
    repo[("config-repo/<br/>Git (GitHub) or local disk")]
    s["student-service<br/>(M2)"]
    c["course-service<br/>(M3)"]
    e["enrollment-service<br/>(M4)"]

    client --> gw
    gw -- "1. fetches its config at startup" --> config
    config --> repo
    gw -- "2. registers + reads registry" --> eureka
    config -- "registers" --> eureka
    gw -. "3. routes by service name" .-> s & c & e
```

### Startup order (and why)

1. **config-server** first: every other client fetches its settings from it.
2. **discovery-server** (Eureka): services register here.
3. **api-gateway**: reads its config (port, routes, CORS) from config-server, then registers in Eureka.

`scripts/start-all.ps1` follows this order and waits for each service's `/actuator/health` to be `UP` before
starting the next one.

### Ports

| Service | Port | Role |
|---|---|---|
| config-server | 8888 | Centralized configuration |
| discovery-server | 8761 | Eureka registry + dashboard |
| api-gateway | 8080 | Single entry point for clients |

---

## 3. config-server: centralized configuration

### What it is

A Spring Boot application with one annotation, `@EnableConfigServer`
(`config-server/src/main/java/tn/fst/sms/config/ConfigServerApplication.java`).
Dependency: `spring-cloud-config-server`.

It exposes the configuration over HTTP. A client named `api-gateway` asks for
`GET /api-gateway/default` and receives the merged content of:

- `config-repo/api-gateway.yml` (specific to the gateway), then
- `config-repo/application.yml` (shared by **all** clients).

The specific file wins over the shared one when a key is in both.

### The config files (`config-repo/`)

`config-repo/` is a plain folder in this repository, not a Maven module.

**`application.yml` — shared by every client:**
- Eureka address: `${EUREKA_URL:http://localhost:8761/eureka/}` (env variable with a default).
- Instance id `${spring.application.name}:${server.port}`, so two instances of the same service on different ports
  (needed in M6) have distinct ids.
- Short Eureka timings for development (see §4).
- Actuator endpoints exposed: `health`, `info`, `refresh`.
- Tracing sampling 1.0 (prepared for Zipkin in M7).

**`api-gateway.yml` — specific to the gateway:** port 8080, routes, CORS, the `gateway` actuator endpoint (§5).

### Two backends

| Backend | Started with | What it reads | Used for |
|---|---|---|---|
| **Git** (default) | `.\scripts\start-all.ps1 -ConfigSource git` | Clones the Git repository and serves `config-repo/` at a given branch | The demo; matches TP1 |
| **native** | `.\scripts\start-all.ps1` (script default) | `config-repo/` directly from disk | Daily development: an edit is visible immediately, no commit, works offline |

Git backend settings (`config-server/src/main/resources/application.yml`):

```yaml
git:
  uri: ${CONFIG_GIT_URI:https://github.com/yassine140903/student-management-microservices.git}
  search-paths: config-repo        # the files are in a sub-folder, not at the repo root
  default-label: ${CONFIG_GIT_LABEL:main}   # branch / tag / commit served by default
  clone-on-start: true             # fail fast at startup if the repo is unreachable
  username: ${CONFIG_GIT_USERNAME:}
  password: ${CONFIG_GIT_PASSWORD:}
```

- The **label** in the URL selects a branch: `GET /api-gateway/default/main` serves branch `main`.
- The response carries a `version` field equal to the **Git commit hash** served: the config is versioned like code.
- **Private repository:** the GitHub repository is private, so the config server authenticates with a
  fine-grained personal access token limited to this repository with read-only *Contents* permission.
  The token lives only in the git-ignored `.env`. Without it, the clone fails with
  `Authentication is required but no CredentialsProvider has been registered`, and the config server does not
  become healthy (this failure was reproduced). A local `file:///` URI needs no token.

### How a client uses it

The gateway's own `application.yml` contains **only** its name and where the config server is:

```yaml
spring:
  application:
    name: api-gateway
  config:
    import: "configserver:${CONFIG_SERVER_URL:http://localhost:8888}"
```

This is the modern **config-first** mechanism (`spring.config.import`), which replaces the old `bootstrap.yml`.
The import is **not optional**: if the config server is down, the gateway refuses to start instead of running
with missing settings.

The config server also registers itself in Eureka (so it appears in the dashboard), with
`fetch-registry: false` since it never calls other services.

---

## 4. discovery-server: Eureka

### What it is

A Spring Boot application with `@EnableEurekaServer`
(`discovery-server/src/main/java/tn/fst/sms/discovery/DiscoveryServerApplication.java`).
Dependency: `spring-cloud-starter-netflix-eureka-server`.

Services register here under their name (`API-GATEWAY`, `CONFIG-SERVER`, later `STUDENT-SERVICE` ...) with their
host and port, and send a heartbeat regularly. A caller asks Eureka for the instances of a name instead of
hard-coding `localhost:8081`. This is what makes load balancing (M6) and moving services possible.

### Configuration (`discovery-server/src/main/resources/application.yml`)

| Setting | Value | Why |
|---|---|---|
| `register-with-eureka`, `fetch-registry` | `false` | Standalone server: it does not register with itself |
| `enable-self-preservation` | `false` | Self-preservation keeps dead instances when many heartbeats are missing; in dev we want them removed |
| `eviction-interval-timer-in-ms` | 5000 | Check for expired leases every 5 s (default 60 s) |
| `response-cache-update-interval-ms` | 5000 | Dashboard and API refresh every 5 s (default 30 s) |

And on the client side (`config-repo/application.yml`):

| Setting | Value (default) | Why |
|---|---|---|
| `lease-renewal-interval-in-seconds` | 5 (30) | Heartbeat every 5 s |
| `lease-expiration-duration-in-seconds` | 15 (90) | An instance with no heartbeat for 15 s is considered dead |
| `registry-fetch-interval-seconds` | 5 (30) | Clients see new/removed instances quickly |

**Why so short?** The stop script kills processes; a killed process never deregisters. With the defaults, a dead
instance would stay in the registry about 90 s and receive traffic. For the failure and load-balancing demos
(M5, M6) it must disappear in about 15 s. **These values are for development only**, not production.

Eureka was not put behind the config server: it is the first thing other services need, so keeping its config
local avoids a dependency loop.

---

## 5. api-gateway: the single entry point

### What it is

Spring Cloud Gateway (reactive, on Netty/WebFlux), dependency `spring-cloud-starter-gateway-server-webflux`
(the new name of the gateway starter in Spring Cloud 2025.0; properties are under
`spring.cloud.gateway.server.webflux.*`). It also includes the config client and the Eureka client.

Clients only know `http://localhost:8080`. The gateway decides which service gets the request.

### Routes (from `config-repo/api-gateway.yml`)

| Route id | Path predicate | Destination |
|---|---|---|
| `student-service` | `/api/students/**`, `/api/departments/**` | `lb://student-service` |
| `course-service` | `/api/courses/**` | `lb://course-service` |
| `enrollment-service` | `/api/enrollments/**` | `lb://enrollment-service` |

- **`lb://` means "load-balanced by name"**: the gateway asks Eureka for the instances of `student-service` and
  Spring Cloud LoadBalancer picks one. No host or port is hard-coded.
- Departments go to student-service because Department lives in that service.
- `discovery.locator.enabled: false`: routes are declared explicitly; the gateway does not generate a route for
  every service it finds in Eureka. Only the paths we choose are public.
- **Today these routes answer `503 Service Unavailable`**: the route matches, but Eureka has no instance of the
  service yet (M2–M4). This is the expected behaviour and proves routing works. A path with no route answers `404`.

### Correlation-id filter

File: `api-gateway/src/main/java/tn/fst/sms/gateway/filter/CorrelationIdFilter.java`.

A **`GlobalFilter`** runs on every routed request. It guarantees that each request carries an
`X-Correlation-Id` header, so that one user request can be followed in the logs of every service it crosses.

```java
String correlationId = resolve(exchange.getRequest().getHeaders().getOrEmpty(HEADER));
// 1. add it to the request sent to the downstream service
ServerHttpRequest request = exchange.getRequest().mutate()
        .headers(headers -> headers.set(HEADER, correlationId)).build();
// 2. add it to the response returned to the client
exchange.getResponse().getHeaders().set(HEADER, correlationId);
```

Rules (`resolve`):

| Incoming header | Result |
|---|---|
| Absent | New UUID |
| Exactly one value matching `[A-Za-z0-9-]{1,64}` | Kept as is |
| Invalid characters, too long (> 64), or the header sent twice | Replaced by a new UUID |

**Why validate?** The value ends up in downstream logs. Accepting any text would let a client inject fake log lines
or huge values. Only a safe, short format is trusted.

The filter has `Ordered.HIGHEST_PRECEDENCE`, so it runs before every other filter and everything after it sees the id.
Being a global filter, it only runs for requests that matched a route.

### CORS

```yaml
globalcors:
  cors-configurations:
    '[/**]':
      allowedOriginPatterns: "http://localhost:[*]"   # any local frontend port
      allowedMethods: [GET, POST, PUT, PATCH, DELETE, OPTIONS]
      allowedHeaders: "*"
      exposedHeaders: [X-Correlation-Id]               # readable by browser JavaScript
      maxAge: 3600                                     # browser caches the preflight 1 h
```

A browser frontend on `http://localhost:5173` is allowed; any other origin (for example `http://evil.example`)
gets `403` on the preflight. CORS is handled once at the gateway, not in each service.

### Actuator and live route reload

- `/actuator/gateway/routes` lists the loaded routes. On Spring Boot 3.4+ exposing the endpoint is not enough:
  it also needs `management.endpoint.gateway.access: unrestricted` (without it the endpoint answers `404`;
  this was found and fixed during M1).
- `POST /actuator/refresh` makes the gateway **re-read its config from the config server and rebuild its routes
  without restarting**. Settings read only at startup (like `server.port`) still need a restart.
- There is no Spring Cloud Bus: each service is refreshed separately.

---

## 6. Run scripts

| Command | What it does |
|---|---|
| `.\scripts\start-all.ps1 -SkipDocker -Only config-server,discovery-server,api-gateway` | Starts the 3 platform services in order on the host JVM and waits for each health check |
| `.\scripts\start-all.ps1 ... -ConfigSource git` | Same, but config-server uses the Git backend (default: `native`) |
| `.\scripts\stop-all.ps1` | Stops every service started by the script, in reverse order |
| `.\scripts\stop-all.ps1 -Only api-gateway` | Stops one service |

Each JVM runs with capped memory, because the whole system must fit in 16 GB with IntelliJ and a browser open:
platform services use `-Xmx192m` plus `-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k` and a metaspace cap.
Services run on the host JVM (not in Docker) because it is lighter under WSL2 and restarts faster.
PIDs are kept in `.run/`, logs in `logs/`.

---

## 7. Tests

`.\mvnw.cmd -B -ntp verify` builds every module and runs **21 tests, all passing**.

| Test class | Tests | What it proves |
|---|---|---|
| `ConfigServerNativeTest` | 4 | The config server serves the **real** `config-repo/` files: the gateway config with its 3 routes, the shared Eureka defaults to every client, the gateway file overriding the shared actuator list; health UP |
| `DiscoveryServerTest` | 3 | The Eureka registry endpoint answers, the dashboard is served, health UP |
| `CorrelationIdFilterTest` | 7 | The rules of §5: valid header kept on request and response, exactly 64 characters kept, missing header → UUID, generated ids differ, invalid headers replaced, repeated header replaced by one UUID, filter runs before every other global filter |
| `ApiGatewayApplicationTest` | 6 | Context and health UP, the 3 routes loaded from the real `config-repo` files, a route with no instance answers 503 and still carries a correlation id, a valid client id is echoed, CORS preflight from localhost allowed, from another origin rejected |
| `BootstrapConfigTest` | 1 | The gateway's own `application.yml` holds only its name and the config-server import |

Design notes worth mentioning:

- The gateway tests use the **real** `config-repo/` files (through `src/test/resources/gateway-test.yml`), not a copy,
  so a broken route in `config-repo` breaks the build.
- They run without a config server or Eureka running; they test the gateway's behaviour, not the network.

---

## 8. Verified live ("Done when" of M1)

| Check | How | Result |
|---|---|---|
| config-server serves the gateway's config | `curl.exe -s http://localhost:8888/api-gateway/default` | JSON with `api-gateway.yml` then `application.yml` |
| Gateway and config-server in Eureka | http://localhost:8761, or `curl.exe -s -H "Accept: application/json" http://localhost:8761/eureka/apps` | `API-GATEWAY` and `CONFIG-SERVER` UP |
| Gateway takes its routes from config-server | Add a path in `config-repo/api-gateway.yml`, `POST /actuator/refresh` | The new path answers `503` (routed); after reverting + refresh it answers `404` (no route) |
| Correlation id | `curl.exe -i` with no / valid / invalid header | Generated UUID / kept / replaced |
| CORS | Preflight from `http://localhost:5173` vs `http://evil.example` | `200` vs `403` |
| Git backend | config-server on a `file:///` clone of this repo at branch `m1-platform` | `version` = commit hash; only committed files served |
| Private GitHub without a token | config-server on the GitHub URI, no token | Fails with `Authentication is required ...` (expected) |

Not yet verified: the Git backend against GitHub **with** a real token (requires the token in `.env` and the branch pushed).

### Measured memory (idle, 5 min 31 s after startup)

Measured with `Get-Process -Id (Get-Content .run\<service>.pid)` (working set):

| Service | Working set |
|---|---|
| config-server | 188.6 MiB |
| discovery-server | 199.4 MiB |
| api-gateway | 199.8 MiB |
| **Total** | **587.9 MiB** |

---

## 9. Problems met and how they were solved

| Problem | Cause | Fix |
|---|---|---|
| `java -jar` failed: jars not runnable | `spring-boot-maven-plugin` missing in the modules | Added it to the 3 module POMs (repackage goal) |
| `/actuator/gateway/routes` returned 404 | Boot 3.4+ defaults the gateway endpoint access to NONE | `management.endpoint.gateway.access: unrestricted` |
| Config server could not clone GitHub | The repository is private | Read-only fine-grained token from `.env` (`CONFIG_GIT_USERNAME`, `CONFIG_GIT_PASSWORD`) |
| A test property could not cancel `spring.config.import` | The import in `application.yml` is processed before test properties | Separate test config file `gateway-test.yml` selected with `spring.config.name` |
| CORS assertions failed with the mock web client | The mocked client bypasses the real CORS handling | Tests use a client bound to the running server |

---

## 10. Deviations from the course TPs

- **Newer versions** (Boot 3.5.16 / Spring Cloud 2025.0.3 instead of 3.1.5 / 2022.0.x): the gateway starter is
  now `spring-cloud-starter-gateway-server-webflux` and its properties moved under
  `spring.cloud.gateway.server.webflux.*`; the gateway actuator endpoint needs explicit access.
- **`spring.config.import` instead of `bootstrap.yml`**: the bootstrap context is deprecated since Spring Cloud 2020.0.
- **No Ribbon**: `lb://` uses Spring Cloud LoadBalancer. Ribbon was removed from Spring Cloud in 2020.0;
  `ribbon.*` properties do nothing anymore.
- **Two config backends** (Git + native) instead of Git only, for offline development.

---

## 11. Live demo script (about 5 minutes)

```powershell
.\mvnw.cmd -B -ntp verify
```
Build + 21 tests → BUILD SUCCESS.

```powershell
.\scripts\start-all.ps1 -SkipDocker -Only config-server,discovery-server,api-gateway
```
Starts the platform in order and waits for health.

```powershell
curl.exe -s http://localhost:8888/api-gateway/default
```
Show the config served to the gateway (two property sources, specific then shared).

Open **http://localhost:8761** → `API-GATEWAY` and `CONFIG-SERVER` are registered.

```powershell
curl.exe -s http://localhost:8080/actuator/gateway/routes
```
The 3 routes, loaded from config-server.

```powershell
curl.exe -s -i http://localhost:8080/api/students
```
`503` (route matched, no instance yet) + a generated `X-Correlation-Id`.

```powershell
curl.exe -s -i -H "X-Correlation-Id: demo-42" http://localhost:8080/api/students
```
The valid id is kept: `X-Correlation-Id: demo-42`.

**Live config change:** edit `config-repo/api-gateway.yml`, append `,/api/students-test/**` to the student route, then:

```powershell
curl.exe -s -X POST http://localhost:8080/actuator/refresh
curl.exe -s -o NUL -w "%{http_code}" http://localhost:8080/api/students-test/x
```
`503` → the new path is routed, without restarting the gateway. Revert the file, refresh again → `404`.

```powershell
.\scripts\stop-all.ps1
```
Stops everything.

---

## 12. Likely questions (and short answers)

**Why a config server?** One place for configuration, versioned in Git: changing a setting does not require
rebuilding a jar, every change has a commit, and environments can be switched by branch (label).

**What happens if the config server is down when the gateway starts?** The gateway refuses to start: the import is
not optional. A service with missing configuration would be worse than a service that does not start.

**Why Eureka instead of hard-coded URLs?** Instances can move or be duplicated (M6: two student-service instances);
callers ask by name. With a URL, adding an instance means changing every caller.

**What does `lb://student-service` do?** The gateway asks Eureka for the instances named `student-service` and
Spring Cloud LoadBalancer chooses one (round-robin by default).

**Why 503 now and not 404?** 404 = no route matches. 503 = a route matches but the service has no instance in Eureka.
It proves the route exists.

**Why turn off Eureka self-preservation?** It protects against network partitions in production by keeping instances
when heartbeats stop. In dev we kill processes on purpose and want them removed within 15 s.

**Why validate the correlation id?** It is copied into logs everywhere; validating prevents log injection and huge headers.

**Refresh vs restart?** `/actuator/refresh` re-reads the config and rebuilds beans marked as refreshable (here the
routes). Values read once at startup, like the port, need a restart.

**Where is Ribbon?** Removed from Spring Cloud in 2020.0. Spring Cloud LoadBalancer replaces it and is used
automatically by `lb://`, `@LoadBalanced` RestTemplate and OpenFeign.

**How are secrets handled?** Passwords and the GitHub token are environment variables loaded from a git-ignored `.env`;
the repository only contains `.env.example` with placeholders.

---

## 13. Git history of M1 (branch `m1-platform`)

| Commit | Message |
|---|---|
| `7d7d4dd` | feat(config): config-server with git and native backends |
| `88c01d2` | feat(discovery): standalone Eureka server |
| `d905572` | feat(gateway): routes from config-repo, correlation-id filter |
| `5797f92` | feat(scripts): -ConfigSource for config-server, -Only for stop-all |
| `9a55596` | docs: M1 platform commands, configuration section, memory sample |
| `fdb95e2` | feat(config): token auth for the private GitHub config repository |

Conventional Commits, one branch per milestone, merged into `main` at the end of the milestone.
