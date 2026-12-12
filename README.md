# Enterprise Network Management System (ENMS 2.0)

JavaFX-based Enterprise Network Management System combining real-network protocol collectors, optional Cisco Packet Tracer 9.0.0 PTMP integration, MySQL persistence, and a 3-layer Hybrid AI diagnostic engine.

## Prerequisites & Build Notes
- **Java 25** (`maven.compiler.release=25`) with **JavaFX 23.0.2**
- **Apache Maven 3.9+** (`C:\Program Files\apache-maven-3.9.16\bin\mvn.cmd`)
- **MySQL 8.x / 9.x**: Copy `src/main/resources/config/db.properties.example` to `src/main/resources/config/db.properties` and set `db.user` / `db.password`.
- **Cisco Packet Tracer 9.0.0** *(required to compile `pt-cep-java-framework-9.0.0.0.jar`)*:
  `pom.xml` defaults `pt.ipc.jar` to `C:/Program Files/Cisco Packet Tracer 9.0.0/help/default/ipc/pt-cep-java-framework-9.0.0.0.jar`. Override with `-Dpt.ipc.jar=/path/to/pt-cep-java-framework-9.0.0.0.jar` if installed elsewhere.
- **Protocol Collector Scope**: `ICMPCollector`, `TCPCollector`, `SNMPCollector` (SNMPv2c), `HttpServiceCollector`, `SyslogCollector` (UDP), `TelemetryCollector` (TCP), and `MulticastDiscoveryCollector` perform live protocol operations; `SSHCollector` and `NetconfCollector` perform TCP transport reachability checks only (ports 22 / 830).

## Build, Test & Run
```powershell
# Java unit & integration tests (uses H2 in-memory MySQL mode)
& "C:\Program Files\apache-maven-3.9.16\bin\mvn.cmd" test

# Launch JavaFX desktop application
& "C:\Program Files\apache-maven-3.9.16\bin\mvn.cmd" javafx:run
```

## Optional Python AI Service
```powershell
pip install -r ai-service/requirements.txt
python -m pytest ai-service/tests
python -m uvicorn app:app --app-dir ai-service --port 8000
```
*(ENMS automatically falls back to its built-in Java statistical & evidence-based AI engine when the Python service is not running.)*
