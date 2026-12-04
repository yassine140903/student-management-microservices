# Commands

Every command needed to build, run, test and demo the project, in the order they are used.
All commands are PowerShell, run from the repository root unless a `cd` says otherwise.

## Build and test

```powershell
# Java is not on PATH on the demo PC: point Maven to a JDK 21
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

cd backend
.\mvnw.cmd verify                       # builds the shared sms-platform library, then tests the six services (H2 in memory, no Docker needed)
.\mvnw.cmd -pl enrollment-service -am verify  # one service only (-am also builds the sms-platform library it uses)
cd ..

cd frontend
npm ci                                  # install dependencies (first time)
npm test -- --watch=false               # unit and screen tests (Vitest)
npm run test:coverage                   # same tests with coverage: frontend/coverage/frontend/index.html
npm run build                           # production build
cd ..
```

## Run the whole stack

```powershell
cd backend
Copy-Item .env.example .env             # first time only
docker compose up --build -d            # build images and start the 13 containers
docker compose ps                       # wait for "healthy"
docker compose logs -f enrollment-service # follow one service's logs
docker compose up --build -d frontend   # rebuild and restart one container after a change (needs internet)
docker compose build                    # build every image ahead of time, while online
.\mvnw.cmd -o verify                     # (in backend/) tests offline, from ~/.m2 only
docker compose down                     # stop everything (data kept in volumes)
docker compose restart axon-server      # before a demo: the unregistered Axon Server stops after 12 hours
```

## Check the platform

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health                      # gateway
Invoke-RestMethod http://localhost:8888/enrollment-service/default           # config served by config-server
Invoke-RestMethod http://localhost:8761/eureka/apps -Headers @{Accept='application/json'}   # Eureka registry
Invoke-RestMethod http://localhost:8080/students                             # business call through the gateway
Invoke-RestMethod http://localhost:8080/enrollments                          # enrollment-service calls student- and course-service (Feign)
'SHOW DATABASES;' | docker compose exec -T mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot'   # (in backend/) one schema per service: courses_db, students_db, enrollments_db
```

## Load balancing

```powershell
# Which student instance answers, through the gateway (alternates student-1 / student-2)
1..6 | ForEach-Object { (Invoke-WebRequest http://localhost:8080/svc/student-service/lb/whoami).Headers['X-Instance-Id'] }
# Same from enrollment-service through Feign
Invoke-RestMethod "http://localhost:8080/svc/enrollment-service/lb/student-calls?n=10"
```

## Resilience and failures

```powershell
# Rate limiter: 12 quick calls on one resource -> 5 x 200 then 429
1..12 | ForEach-Object { try { (Invoke-WebRequest http://localhost:8080/courses).StatusCode } catch { $_.Exception.Response.StatusCode.value__ } }

# Failure switches (any business service): LATENCY, ERROR, BAD_RESPONSE, UNAVAILABLE
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/course-service/chaos -ContentType 'application/json' -Body '{"mode":"UNAVAILABLE"}'
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/enrollment-service/chaos -ContentType 'application/json' -Body '{"misroute":true}'
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/svc/course-service/chaos      # back to normal
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/svc/enrollment-service/chaos

# Circuit breaker states and forcing one closed
Invoke-RestMethod http://localhost:8083/actuator/circuitbreakers
Invoke-RestMethod -Method Post -Uri http://localhost:8083/actuator/circuitbreakers/courseClient -ContentType 'application/json' -Body '{"updateState":"CLOSE"}'

# Real outages
docker compose stop course-service ; docker compose start course-service     # service down / back
docker compose stop mysql ; docker compose start mysql                       # database down / back
Invoke-RestMethod -Method Post http://localhost:8080/svc/course-service/chaos/crash    # crash: Docker restarts it
```

## CQRS

```powershell
# Command: 202 Accepted with {"courseId": "..."}
$r = Invoke-RestMethod -Method Post -Uri http://localhost:8080/cqrs/courses -ContentType 'application/json' `
  -Body '{"code":"CQ-001","name":"Cours CQRS","credit":3}'
Invoke-RestMethod "http://localhost:8080/cqrs/courses/$($r.courseId)"   # query on the read model (projection)
Invoke-RestMethod http://localhost:8080/cqrs/courses                     # all courses of the read model
```

## Quality

```powershell
# Coverage report per service in backend/<service>/target/site/jacoco/index.html
cd backend
.\mvnw.cmd org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.13:report
cd ..

# Local SonarQube fallback (works without internet once the images are pulled)
cd backend; docker compose --profile sonar up -d sonarqube; cd ..   # http://localhost:9000
docker pull sonarsource/sonar-scanner-cli                           # once, with internet
# Token: SonarQube > My Account > Security > Generate token, then SONAR_TOKEN=... in backend/.env
cd backend; docker compose stop; cd ..                               # stop the demo stack first: not enough memory for both
.\scripts\sonar-local.ps1               # build + tests + coverage + analysis
.\scripts\sonar-local.ps1 -SkipBuild    # analysis only, reuses the last build
.\scripts\sonar-local.ps1 -Offline      # Maven offline mode (only ~/.m2)
cd backend; docker compose --profile sonar stop sonarqube; cd ..     # free ~2 GiB before the demo if needed
```

## Memory

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.CPUPerc}}"
```
