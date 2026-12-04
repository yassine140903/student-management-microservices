# Commands

Every command needed to build, run, test and demo the project, in the order they are used.
All commands are PowerShell, run from the repository root unless a `cd` says otherwise.

## Build and test

```powershell
# Java is not on PATH on the demo PC: point Maven to a JDK 21
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

cd backend
.\mvnw.cmd verify                       # builds and tests the six services (H2 in memory, no Docker needed)
.\mvnw.cmd -pl purchase-service verify  # one service only
cd ..

cd frontend
npm ci                                  # install dependencies (first time)
npm test -- --watch=false               # unit tests (Vitest)
npm run build                           # production build
cd ..
```

## Run the whole stack

```powershell
cd backend
Copy-Item .env.example .env             # first time only
docker compose up --build -d            # build images and start the 13 containers
docker compose ps                       # wait for "healthy"
docker compose logs -f purchase-service # follow one service's logs
docker compose up --build -d frontend   # rebuild and restart one container after a change (needs internet)
docker compose build                    # build every image ahead of time, while online
.\mvnw.cmd -o verify                     # (in backend/) tests offline, from ~/.m2 only
docker compose down                     # stop everything (data kept in volumes)
docker compose restart axon-server      # before a demo: the unregistered Axon Server stops after 12 hours
```

## Check the platform

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health                      # gateway
Invoke-RestMethod http://localhost:8888/purchase-service/default             # config served by config-server
Invoke-RestMethod http://localhost:8761/eureka/apps -Headers @{Accept='application/json'}   # Eureka registry
Invoke-RestMethod http://localhost:8080/produits                             # business call through the gateway
```

## Load balancing

```powershell
# Which supplier instance answers, through the gateway (alternates supplier-1 / supplier-2)
1..6 | ForEach-Object { (Invoke-WebRequest http://localhost:8080/svc/supplier-service/lb/whoami).Headers['X-Instance-Id'] }
# Same from purchase-service through Feign
Invoke-RestMethod "http://localhost:8080/svc/purchase-service/lb/supplier-calls?n=10"
```

## Resilience and failures

```powershell
# Rate limiter: 12 quick calls on one resource -> 5 x 200 then 429
1..12 | ForEach-Object { try { (Invoke-WebRequest http://localhost:8080/stocks).StatusCode } catch { $_.Exception.Response.StatusCode.value__ } }

# Failure switches (any business service): LATENCY, ERROR, BAD_RESPONSE, UNAVAILABLE
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/product-service/chaos -ContentType 'application/json' -Body '{"mode":"UNAVAILABLE"}'
Invoke-RestMethod -Method Put -Uri http://localhost:8080/svc/purchase-service/chaos -ContentType 'application/json' -Body '{"misroute":true}'
Invoke-RestMethod -Method Delete -Uri http://localhost:8080/svc/product-service/chaos   # back to normal

# Circuit breaker states and forcing one closed
Invoke-RestMethod http://localhost:8083/actuator/circuitbreakers
Invoke-RestMethod -Method Post -Uri http://localhost:8083/actuator/circuitbreakers/productClient -ContentType 'application/json' -Body '{"updateState":"CLOSE"}'

# Real outages
docker compose stop product-service ; docker compose start product-service   # service down / back
docker compose stop mysql ; docker compose start mysql                       # database down / back
Invoke-RestMethod -Method Post http://localhost:8080/svc/product-service/chaos/crash   # crash: Docker restarts it
```

## CQRS

```powershell
$id = Invoke-RestMethod -Method Post -Uri http://localhost:8080/cqrs/produits -ContentType 'application/json' `
  -Body '{"codeProduit":"CQRS-1","libelleProduit":"Produit CQRS","prix":10}'
Invoke-RestMethod http://localhost:8080/cqrs/produits/$id      # read model (projection)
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
