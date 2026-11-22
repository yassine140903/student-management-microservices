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
docker exec -it sms-mysql mysql -ustudent_svc -p -h127.0.0.1 -e "SHOW DATABASES;"
```
Logs in as the student-service user (password from `.env`): it only sees `student_db`.

```powershell
docker exec -it sms-mysql mysql -ustudent_svc -p -h127.0.0.1 -e "CREATE TABLE course_db.x(id int);"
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
