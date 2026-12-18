# Windows and Git Bash

## Docker paths

Git Bash can convert container paths into Windows paths. Prefix commands
that pass container paths with `MSYS_NO_PATHCONV=1`.

```bash
MSYS_NO_PATHCONV=1 docker exec -it <container> /bin/sh
```

For interactive shells in Git Bash, use `winpty` when installed.

```bash
MSYS_NO_PATHCONV=1 winpty docker exec -it <container> /bin/sh
```

## Occupied ports

In PowerShell or Command Prompt, replace the port below with the port to check.

```powershell
netstat -ano | findstr :8080
Get-Process -Id <PID>
```

## Kafka in local Docker

Configure `advertised.listeners` so clients receive an address they can reach.
Host clients typically need a published localhost port, while container clients
need the broker's Compose service hostname and internal port. Configure separate
listeners when both client types are used.
