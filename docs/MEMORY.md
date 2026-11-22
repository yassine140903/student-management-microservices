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

Not measured yet. The Spring services have no code until M1.
