# Memory measurements

Measured numbers only, each with date and command. Targets: infra JVMs `-Xmx192m`, business JVMs `-Xmx256m`, MySQL 512 MiB, Axon Server 768 MiB, Zipkin 384 MiB, Prometheus and Grafana 256 MiB each.
Anything not listed here has **not been measured**.

## Machine

- Windows 11, 16 GB RAM, Docker Desktop 28.0.4 on WSL2.
- No `%UserProfile%\.wslconfig` (checked 2026-11-22), so WSL2 uses its default cap.
  `docker info --format '{{.MemTotal}}'` reports **8133103616 bytes (7.57 GiB)** available to the Docker VM.
  A 4 GB WSL2 cap is planned but not applied yet; that waits until the full stack has been measured (M8).

## M0: `core` profile, idle (2026-11-22)

Command, run about 8 minutes after `docker compose --profile core up -d`, with no clients connected:

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}" sms-mysql sms-axonserver
```

| Container | Image | Mem usage | Limit | % of limit |
|---|---|---|---|---|
| sms-mysql | mysql:8.4.13 | 203.1 MiB | 512 MiB | 39.67 % |
| sms-axonserver | axoniq/axonserver:2026.1.8 | 643.4 MiB | 768 MiB | 83.78 % |
| **Total** | | **846.5 MiB** | 1280 MiB | |

Second sample with the same command, about 16 minutes after start (after a few manual `mysql` queries):

| Container | Mem usage | Limit | % of limit | CPU |
|---|---|---|---|---|
| sms-mysql | 237.2 MiB | 512 MiB | 46.32 % | 0.39 % |
| sms-axonserver | 656.8 MiB | 768 MiB | 85.52 % | 0.43 % |
| **Total** | **894.0 MiB** | 1280 MiB | | |

The first sample's 22 % Axon CPU was startup work; it was idle by the second sample.

Notes:
- MySQL runs with `--performance-schema=OFF --innodb-buffer-pool-size=128M --max-connections=100`.
- Axon Server runs with `-Xms256m -Xmx512m` (`JAVA_TOOL_OPTIONS`). Its container usage covers heap plus
  metaspace, threads and off-heap buffers, so it sits close to the 768 MiB cap while idle.
  It still has to be watched under load in M3.

## Host JVMs

Only the three M1 platform services have been measured (section below). The business services are not measured yet.

## M0 review: `core` profile (2026-11-27)

Both samples use the same command as above:

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}\t{{.MemPerc}}\t{{.CPUPerc}}" sms-mysql sms-axonserver
```

Sample 1, measured by the reviewer at 2026-11-27T08:08:57Z, about 50 s after the containers started. **This was taken during startup, so it is not comparable to the M0 idle numbers above.**

| Container | Mem usage | Limit | % of limit | CPU |
|---|---|---|---|---|
| sms-mysql | 224 MiB | 512 MiB | 43.75 % | 0.33 % |
| sms-axonserver | 694.6 MiB | 768 MiB | 90.45 % | 1.84 % |

Sample 2, measured at 2026-11-27T08:24:41Z, **8 min 49 s** after the re-created `sms-axonserver` container started (`StartedAt` 2026-11-27T08:15:51.7Z). **Caveat: this Axon Server never became healthy.** After the `axon-log` volume was added, it started with an empty replication log on top of the old data volume and logged `Last applied index ... is higher than last log index 0`, so the healthcheck stayed failing (status `unhealthy`, HTTP 503 on :8024). The Axon figure is therefore a partly started server, not a normal idle one; MySQL was not affected.

| Container | Mem usage | Limit | % of limit | CPU |
|---|---|---|---|---|
| sms-mysql | 256.2 MiB | 512 MiB | 50.03 % | 0.28 % |
| sms-axonserver | 646.5 MiB | 768 MiB | 84.18 % | 0.59 % |

Note: Axon Server sits at about 85-90 % of its 768 MiB cap in every sample so far (83.78 %, 85.52 %, 90.45 %, 84.18 %). This must be addressed before the CQRS work in M3 (raise `mem_limit` or lower the heap); which one is not decided. `mem_limit` and the heap were not changed here.

## M1: platform JVMs, idle (2026-11-27)

`config-server` (native profile), `discovery-server` and `api-gateway` started together with
`.\scripts\start-all.ps1 -SkipDocker -Only config-server,discovery-server,api-gateway` (each with `-Xmx192m`, the other JVM flags
from `scripts\common.ps1`). All three were healthy at 10:14:10; the sample below was taken at 10:19:41, **5 min 31 s after the
last service became healthy** (5 min 50 s after the script started). No request was sent to the services after the script's own health checks; Eureka listed `CONFIG-SERVER` and `API-GATEWAY` as UP right after the sample.

```powershell
Get-Process -Id (Get-Content .run\<service>.pid) | Select-Object Id, @{n='WS(MiB)';e={[math]::Round($_.WorkingSet64/1MB,1)}}
```

| Service | PID | Working set (MiB) | `-Xmx` |
|---|---|---|---|
| config-server | 8052 | 188.6 | 192m |
| discovery-server | 3056 | 199.4 | 192m |
| api-gateway | 14024 | 199.8 | 192m |
| **Total** | | **587.9** | |

Working set is the resident memory of the Windows process (heap plus metaspace, thread stacks and off-heap buffers), so it can exceed `-Xmx`.
Single sample: not repeated, and not measured under load. Docker containers were not running during this sample.
