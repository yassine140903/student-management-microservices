# Memory

Measured values only. Each entry gives the date, the state of the stack and the command used.

The first three entries were measured on the previous domain of this repository (a purchasing
application with product-, supplier- and purchase-service), before the rebuild as student management.
The topology was the same (13 containers, same images for the platform), but the business services
were different code: those numbers are kept for reference, not as a measure of the current stack.

## 2026-12-04: student management stack, idle after running the 12 scenarios

PC and Docker as below (7.575 GiB Docker limit, no `.wslconfig`). Stack: the 13 containers of `backend/compose.yaml`
after the rebuild (`docker compose down -v --remove-orphans`, then `docker compose up --build -d`), seed data on, all
12 scenarios run once in the browser. course-service had restarted once (crash scenario). SonarQube not running.

Command, from `backend/`:

```powershell
docker stats --no-stream --format "{{.Name}}	{{.MemUsage}}	{{.MemPerc}}"
```

| Container | Memory | % of the Docker limit |
|---|---|---|
| axon-server | 750.7 MiB | 9.68 % |
| course-service | 533.4 MiB | 6.88 % |
| enrollment-service | 489.3 MiB | 6.31 % |
| grafana | 463.5 MiB | 5.98 % |
| mysql | 461.7 MiB | 5.95 % |
| student-service | 416.8 MiB | 5.37 % |
| student-service-2 | 385.8 MiB | 4.97 % |
| discovery-server | 355.6 MiB | 4.59 % |
| api-gateway | 325.2 MiB | 4.19 % |
| config-server | 296.7 MiB | 3.82 % |
| zipkin | 294.9 MiB | 3.80 % |
| prometheus | 55.4 MiB | 0.71 % |
| frontend (Nginx) | 16.5 MiB | 0.21 % |
| **Total** | **4,845.5 MiB (4.7 GiB)** | |

Same moment on the Windows side (Docker Desktop, the Claude app with its browser pane; IntelliJ closed):
`vmmemWSL` working set 4,579 MB (`Get-Process vmmem*`), free physical memory 1.48 GB
(`(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1MB`). With IntelliJ open: **not measured**.

## 2026-12-04 (previous domain): full stack, idle after running the 12 scenarios

PC: Windows 11, 16 GB RAM (15.6 GB visible), Docker Desktop on WSL2 with its default limit (7.575 GiB, no `.wslconfig`).
Stack: the 13 containers of `backend/compose.yaml`, with no `mem_limit` and no JVM heap caps. SonarQube was not running.

Command, from `backend/`:

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}"
```

| Container | Memory | % of the Docker limit |
|---|---|---|
| axon-server | 787.8 MiB | 10.16 % |
| purchase-service | 554 MiB | 7.14 % |
| product-service | 527.7 MiB | 6.80 % |
| supplier-service | 477.8 MiB | 6.16 % |
| supplier-service-2 | 457.9 MiB | 5.90 % |
| mysql | 452.7 MiB | 5.84 % |
| discovery-server | 408.5 MiB | 5.27 % |
| grafana | 331 MiB | 4.27 % |
| api-gateway | 323.9 MiB | 4.18 % |
| zipkin | 283.3 MiB | 3.65 % |
| config-server | 253.2 MiB | 3.26 % |
| prometheus | 45.0 MiB | 0.58 % |
| frontend (Nginx) | 16.3 MiB | 0.21 % |
| **Total** | **about 4,921 MiB (4.8 GiB)** | |

The total is the sum of the `docker stats` column. The `MemUsage` and `vmmemWSL` figures were read with this command:

```powershell
Get-Process | Sort-Object WorkingSet64 -Descending | Select-Object -First 8 Name, @{n='WS_MB';e={[int]($_.WorkingSet64/1MB)}}
```

The same check on the Windows side, with Docker Desktop, a browser and the Claude app open:

- `vmmemWSL` (the WSL2 virtual machine): 6,755 MB working set. That is more than the containers' 4.8 GiB, because it also counts the Linux kernel, its page cache and Docker's engine.
- Free physical memory for Windows: 0.7 GB, read with `Get-CimInstance Win32_OperatingSystem` (`FreePhysicalMemory`).

### What this means for the demo

The stack fits inside Docker's 7.6 GiB limit, but Windows has little free memory left. IntelliJ was not open during this measurement, so its memory use with the stack running is **not measured**. Measure again with IntelliJ and the browser open before the demo. If the PC starts swapping, the options are, in order:

1. close what is not needed for the demo;
2. stop the second instance of the load-balanced service outside the load-balancing scenario;
3. cap JVM heaps or set `mem_limit` (a Compose change: decide first).

## 2026-12-04 (previous domain): local SonarQube added to the running stack

Started with `docker compose --profile sonar up -d sonarqube` while the 13 containers were running, then measured once SonarQube reported `UP`.
Commands: `docker stats --no-stream --format "{{.Name}} {{.MemUsage}}"` and `Get-CimInstance Win32_OperatingSystem` (`FreePhysicalMemory`).

| Container | Memory |
|---|---|
| sonarqube (`sonarqube:community`, server 26.12.0) | 1.994 GiB |

That brings the containers to about 6.8 GiB of Docker's 7.575 GiB limit, and Windows showed 0.9 GB free at that moment.
For the demo, run the analysis beforehand. Then show the dashboard with only SonarQube running, or stop SonarQube while running the scenarios.

### Scanner with the full stack: Docker engine crash (2026-12-04, previous domain)

`scripts/sonar-local.ps1` was run with the 13 containers and SonarQube up. It failed twice in the same place: when the TypeScript analysis started its Node.js process. The third, detached run took the **Docker engine** down: every `docker` command answered `500 Internal Server Error`, and the `vmmemWSL` working set fell from 6,755 MB to 1,339 MB. `dmesg` in the Docker VM showed no OOM-killer line, so the exact cause is not proven. Memory pressure is the likely cause, because Docker was already using about 6.8 GiB of its 7.575 GiB.

Recovery: `docker desktop restart`. The engine came back within about 5 s, and the containers restarted on their own (`restart: unless-stopped`).

Fix in the script: the scanner container is capped (`--memory 3g`, Java `-Xmx1g`, Node.js `sonar.javascript.node.maxspace=1536`), and the script warns when the demo stack is running. With the demo stack stopped and only SonarQube running, the analysis succeeded twice (147 s, then 88 s with `-SkipBuild`). Not tested again with the full stack running: stop it first.
