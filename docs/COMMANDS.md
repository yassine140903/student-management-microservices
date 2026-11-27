# Commands, milestone by milestone

Every command needed to reproduce the work, with one line on what it does. Windows 11, PowerShell, run
from the repository root unless noted. This file feeds the validation presentation.

---

## M0: Scaffold and environment

### Prerequisites

```powershell
& "$env:JAVA_HOME\bin\java.exe" -version
```
Shows the JDK the build uses (here: OpenJDK 21.0.7 from `JAVA_HOME`; the code targets Java 17 via `<java.version>17</java.version>`).

```powershell
docker info --format "{{.ServerVersion}} cpus={{.NCPU}} mem={{.MemTotal}}"
```
Checks Docker Desktop is running and how much memory its WSL2 VM has (28.0.4, 7.57 GiB here).

### Repository

```powershell
git init -b main
```
Creates the new repository; the monolith repo stays untouched as the porting source.

```powershell
Copy-Item .env.example .env
```
Creates the local, git-ignored secrets file; then set every password in it (letters, digits, `-`, `_`).

```powershell
git check-ignore -v .env .env.example
```
Proves `.env` is ignored and `.env.example` is not.

### Versions

```powershell
curl.exe -s https://repo.maven.apache.org/maven2/org/springframework/cloud/spring-cloud-build/4.3.4/spring-cloud-build-4.3.4.pom | Select-String "<spring-boot.version>"
```
Shows the Boot version Spring Cloud 2025.0.3 is built against (3.5.15); we use the next patch, 3.5.16.

```powershell
curl.exe -s https://repo.maven.apache.org/maven2/org/axonframework/axon-bom/4.13.3/axon-bom-4.13.3.pom | Select-String "<axon.version>|connector-java.version"
```
Shows that `axon-bom` 4.13.3 manages Axon Framework 4.13.2 and axonserver-connector-java 2026.0.0.

### Build

```powershell
.\mvnw.cmd -B -ntp verify
```
Builds and tests all six modules through the parent POM (BUILD SUCCESS, 7 reactor projects, 1:45 min on the first run including downloads).

```powershell
.\mvnw.cmd -B -ntp -q dependency:list "-DincludeGroupIds=org.springframework.boot,org.springframework.cloud,org.springframework,org.axonframework,io.github.resilience4j,org.springdoc,io.github.openfeign,com.mysql,org.wiremock,org.projectlombok" "-DoutputFile=target/deps.txt"
```
Writes each module's resolved versions to `<module>\target\deps.txt`, which proves the BOMs resolve together.

### Infrastructure (`core` profile)

```powershell
docker compose config --quiet
```
Validates `docker-compose.yml` and checks that every required `.env` variable is set.

```powershell
docker compose --profile core up -d
```
Starts MySQL (host port 3307) and Axon Server (8024 dashboard, 8124 gRPC).

```powershell
docker compose ps
```
Shows container state; `sms-mysql` must say `(healthy)`.

```powershell
curl.exe -s http://localhost:8024/actuator/health
```
Axon Server health (`"status":"UP"`).

```powershell
curl.exe -s -o NUL -w "%{http_code}" http://localhost:8024/
```
Axon Server dashboard is reachable (200). Open http://localhost:8024 in the browser.

```powershell
docker logs sms-mysql 2>&1 | Select-String "init:"
```
Confirms the init script created the three schemas and users.

```powershell
docker exec -it sms-mysql mysql -ustudent_svc -p --host=127.0.0.1 -e "SHOW DATABASES;"
```
Logs in as the student-service user (password from `.env`): it only sees `student_db`.

```powershell
docker exec -it sms-mysql mysql -ustudent_svc -p --host=127.0.0.1 -e "CREATE TABLE course_db.x(id int);"
```
Proves the schema boundary: fails with `ERROR 1142 ... CREATE command denied`.

```powershell
docker logs sms-axonserver 2>&1 | Select-String "LICENSE"
```
Shows Axon Server's licensing messages (2026.1.8 runs a 12 h trial without a license).

### Memory

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}" sms-mysql sms-axonserver
```
Idle memory of the `core` profile; results are recorded in `docs/MEMORY.md`.

### Run scripts

```powershell
.\scripts\start-all.ps1
```
Starts the `core` containers, waits for health, then starts every built service in order (in M0 all six are skipped: no code yet).

```powershell
.\scripts\stop-all.ps1 -Docker
```
Stops the Java services (reverse order) and the containers; named volumes keep the data.

```powershell
docker compose --profile core down -v
```
Stops the containers **and deletes their volumes**; use it to re-run the MySQL init script from scratch.

---

## M0 review fixes (2026-11-27)

```powershell
git switch -c fix/m0-review
```
Creates the branch for the review fixes.

```powershell
git update-index --chmod=+x mvnw docker/mysql/init/01-schemas-and-users.sh
```
Marks both scripts executable in the Git index (Windows does not track the bit), so `./mvnw` and the MySQL init script work on Linux CI.

```powershell
git ls-files -s mvnw docker/mysql/init/01-schemas-and-users.sh
```
Shows the recorded file mode; both must start with `100755`.

```powershell
docker compose config --quiet
```
Validates `docker-compose.yml` after adding the `axon-log` volume (exit code 0).

```powershell
docker compose --profile core up -d
```
Re-creates `sms-axonserver` with the new `axon-log` volume; MySQL is left running.

```powershell
docker inspect -f "{{.State.Health.Status}}" sms-axonserver
```
Prints `healthy` once Axon Server has started.

```powershell
docker inspect -f "{{range .Mounts}}{{.Name}}:{{.Destination}} {{end}}" sms-axonserver
```
Lists the volumes mounted into Axon Server; `sms_axon-log` must be on `/axonserver/log`.

```powershell
docker inspect -f "{{.State.StartedAt}}" sms-axonserver
```
Start time of the current Axon Server container, used to time the memory sample.

```powershell
docker logs sms-axonserver 2>&1 | Select-String "Shutdown scheduled"
```
Shows the trial shutdown time that Axon Server logs (start time plus 12 h).

```powershell
docker exec -it sms-mysql mysql -ustudent_svc -p --host=127.0.0.1 -e "SHOW DATABASES;"
```
Re-checks the schema boundary: only `information_schema`, `performance_schema` and `student_db` are listed. `--host=` is written with `=` because Windows PowerShell 5.1 turns an unquoted `-h127.0.0.1` into `127`.

```powershell
docker exec -it sms-mysql mysql -ustudent_svc -p --host=127.0.0.1 -e "CREATE TABLE course_db.x(id int);"
```
Fails with `ERROR 1142 ... CREATE command denied`: the student user cannot write to another service's schema.

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}" sms-mysql sms-axonserver
```
Memory sample of the `core` containers; results are in `docs/MEMORY.md`.

```powershell
.\mvnw.cmd -B -ntp verify
```
Full build after the fixes (must end with BUILD SUCCESS).

### One-time Axon Server reset for environments created before the `axon-log` volume

An Axon Server that already ran with the old compose file keeps its replication log in an anonymous volume.
After the change it starts with an empty `sms_axon-log` next to the old `sms_axon-data`, logs
`Last applied index ... is higher than last log index 0` and stays unhealthy (HTTP 503 on :8024).
The M0 Axon Server had stored no events, so the fix was to start it from fresh volumes. **This deletes all
Axon Server data (events included) and cannot be undone**; MySQL is not affected.

```powershell
docker compose --profile core rm -s -f axonserver
```
Stops and removes the Axon Server container (MySQL keeps running).

```powershell
docker volume rm sms_axon-data sms_axon-events sms_axon-log
```
Deletes the three Axon Server volumes.

```powershell
docker compose --profile core up -d axonserver
```
Starts Axon Server on fresh volumes; `docker inspect -f "{{.State.Health.Status}}" sms-axonserver` reaches `healthy`.

```powershell
docker compose --profile core rm -s -f axonserver; docker compose --profile core up -d axonserver
```
Proves the fix: after removing and re-creating the container (what `docker compose down` + `up` does), Axon
Server becomes `healthy` again and its log shows no `FatalState`.

---

## M1: Platform (config-server, discovery-server, api-gateway)

M1 needs no Docker. Run everything from the repository root in PowerShell.

### Build and test

```powershell
.\mvnw.cmd -B -ntp verify
```
Builds all modules, runs the tests (config-server 4, discovery-server 3, api-gateway 14) and repackages the three platform modules as runnable Spring Boot jars.

```powershell
.\mvnw.cmd -B -ntp -pl api-gateway verify
```
Builds and tests a single module (here the gateway).

### Start and stop

```powershell
.\scripts\start-all.ps1 -SkipDocker -Only config-server,discovery-server,api-gateway
```
Starts the three services in order (config, discovery, gateway) on the host JVM with `-Xmx192m` and waits for each `/actuator/health` to be UP. config-server uses the `native` profile (`config-repo/` from disk) by default.

```powershell
.\scripts\stop-all.ps1
```
Stops all services started by the script (force-kill, reverse order). Docker is left alone.

```powershell
.\scripts\stop-all.ps1 -Only api-gateway; .\scripts\start-all.ps1 -SkipDocker -Only api-gateway
```
Restarts just the gateway (the restart path for a config change; it re-reads its config from the config server on start).

### Check the platform

```powershell
curl.exe -s http://localhost:8888/api-gateway/default
```
Shows the configuration the config server serves to the gateway: `api-gateway.yml` first, then the shared `application.yml`. With `native` the property source names are `file:config-repo/...`.

```powershell
curl.exe -s http://localhost:8888/actuator/health
```
Config server health (must be `UP` on the native profile).

```powershell
curl.exe -s -H "Accept: application/json" http://localhost:8761/eureka/apps
```
Lists what is registered in Eureka: `CONFIG-SERVER` and `API-GATEWAY`. config-server starts before Eureka, so it needs a few heartbeats (5 s each) after Eureka comes up before it appears. Open http://localhost:8761 for the dashboard.

```powershell
curl.exe -s http://localhost:8080/actuator/gateway/routes
```
Lists the routes the gateway loaded from config-server: `student-service`, `course-service`, `enrollment-service`.

```powershell
curl.exe -s -i http://localhost:8080/api/students
```
Sends a request with no correlation header: `503 Service Unavailable` (no `student-service` instance yet; expected until M2) and a generated `X-Correlation-Id` response header.

```powershell
curl.exe -s -i -H "X-Correlation-Id: demo-42" http://localhost:8080/api/students
```
A valid id (letters, digits, `-`, at most 64 characters) is kept: the response carries `X-Correlation-Id: demo-42`.

```powershell
curl.exe -s -i -H "X-Correlation-Id: bad value;<x>" http://localhost:8080/api/students
```
An invalid id is replaced by a generated UUID.

```powershell
curl.exe -s -i -X OPTIONS -H "Origin: http://localhost:5173" -H "Access-Control-Request-Method: POST" http://localhost:8080/api/students
```
CORS preflight from a local frontend: `200` with `Access-Control-Allow-Origin: http://localhost:5173`. The same request with `Origin: http://evil.example` gets `403`.

### Change a route without restarting (refresh)

1. Edit `config-repo/api-gateway.yml`, for example append `,/api/students-test/**` to the student route's `Path=` predicate. In `native` mode the config server serves the file as soon as it is saved.
2. Re-read the config on the gateway:

```powershell
curl.exe -s -X POST http://localhost:8080/actuator/refresh
```
The gateway re-reads its configuration from the config server and rebuilds its routes. It answers with the list of property keys that changed.

3. Check the result:

```powershell
curl.exe -s http://localhost:8080/actuator/gateway/routes
```
The student route now lists the new path. Revert the file and refresh again to go back.

### Git backend

```powershell
$env:CONFIG_GIT_URI = 'file:///C:/Users/benje/Iter/student-management-microservices'
$env:CONFIG_GIT_LABEL = 'm1-platform'
.\scripts\stop-all.ps1 -Only config-server
.\scripts\start-all.ps1 -SkipDocker -Only config-server -ConfigSource git
```
Restarts only the config server on the Git backend, cloning this local repository at branch `m1-platform` (nothing is pushed). Only committed files are served.

```powershell
curl.exe -s http://localhost:8888/api-gateway/default
```
Now the property source names are `file:///.../config-repo/api-gateway.yml` (the Git clone) and the response has a `version` equal to the commit hash (`git rev-parse m1-platform`).

```powershell
curl.exe -s http://localhost:8888/api-gateway/default/main
```
Asks for another label: branch `main` has no `config-repo/` yet, so the response has no property sources.

```powershell
Remove-Item Env:CONFIG_GIT_URI, Env:CONFIG_GIT_LABEL
.\scripts\stop-all.ps1 -Only config-server
.\scripts\start-all.ps1 -SkipDocker -Only config-server -ConfigSource native
```
Switches back to the native backend.

### Git backend on GitHub (private repository, token)

The GitHub repository is private, so the config server authenticates with a fine-grained personal access token
(this repository only, read-only *Contents*). Create it on GitHub under Settings > Developer settings >
Personal access tokens > Fine-grained tokens, then put it in `.env`:

```powershell
notepad .env
```
Set `CONFIG_GIT_USERNAME=<your GitHub username>` and `CONFIG_GIT_PASSWORD=<the token>`; `.env` is git-ignored.

```powershell
.\scripts\stop-all.ps1 -Only config-server
.\scripts\start-all.ps1 -SkipDocker -Only config-server -ConfigSource git
```
Clones the GitHub repository with the token (branch `main` by default; set `$env:CONFIG_GIT_LABEL` for another branch, which must be pushed).

```powershell
curl.exe -s http://localhost:8888/api-gateway/default
```
The property source names now start with `https://github.com/...`, and `version` is the commit hash on GitHub.

```powershell
Select-String -Path logs\config-server.log -Pattern "TransportException" | Select-Object -First 1
```
If the config server never becomes healthy: shows the Git error. `Authentication is required but no CredentialsProvider has been registered` means the token is missing from `.env`.

### Memory

```powershell
Get-Process -Id (Get-Content .run\config-server.pid) | Select-Object Id, @{n='WS(MiB)';e={[math]::Round($_.WorkingSet64/1MB,1)}}
```
Working set of one service JVM (repeat for `discovery-server` and `api-gateway`); the numbers are recorded in `docs/MEMORY.md`.
