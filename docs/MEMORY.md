# Memory

Measured values only. Each entry gives the date, the state of the stack and the command used.

## 2026-12-04: full stack, idle after running the 12 scenarios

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
2. stop `supplier-service-2` outside the load-balancing scenario;
3. cap JVM heaps or set `mem_limit` (a Compose change: decide first).
