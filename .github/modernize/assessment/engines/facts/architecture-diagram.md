# Architecture Diagram

The application is a Java worker that processes PostgreSQL tasks concurrently and writes a shared append-only log. Docker Compose starts the database, initializes the task table, and scales worker containers.

## Application Architecture

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
~~~mermaid
flowchart TD
    subgraph aWorker["Worker application"]
        subgraph aDomain["Domain layer"]
            aRecords["Input and result records"]
        end
        subgraph aApplication["Application layer"]
            aUseCase["Task processing"]
            aProcessor["Uppercase processor"]
        end
        subgraph aInfrastructure["Infrastructure layer"]
            aPersistence["JDBC and HikariCP"]
            aFile["Locked file writer"]
        end
    end
    aDatabase[("PostgreSQL 16")]
    aSharedLog["Shared log volume"]

    aUseCase -->|"uses domain records"| aRecords
    aUseCase -->|"processes task"| aProcessor
    aUseCase -->|"stores task and result"| aPersistence
    aPersistence -->|"SQL transactions"| aDatabase
    aUseCase -->|"appends result line"| aFile
    aFile -->|"writes shared file"| aSharedLog
~~~

### Technology Stack Summary

| Layer | Technology | Version | Purpose |
|---|---|---:|---|
| Runtime | Java | 17 | Runs worker threads and application code |
| Build | Maven | 3.9.9 in Docker | Compiles, tests, and packages the application |
| Database | PostgreSQL | 16 | Stores pending tasks and processed results |
| Data access | JDBC and PostgreSQL JDBC driver | 42.7.13 | Executes SQL, locks, and transactions |
| Connection pool | HikariCP | 4.0.3 | Reuses database connections |
| Test framework | JUnit Jupiter | 6.1.3 | Runs unit and file-writer concurrency tests |
| Container runtime | Docker Compose | Compose configuration | Starts PostgreSQL, initialization, and scalable workers |
| Logging | Java NIO file channels | Java 17 | Appends synchronized records to a shared file |

### Data Storage & External Services

PostgreSQL is the only persistent data service. The `input` table stores work and status; `result` stores each output and references its input. Docker Compose publishes PostgreSQL on host port 5433 while containers connect to `db:5432`. Workers share `./shared` mounted at `/shared` for the append-only log. There are no external APIs, caches, or message brokers.

### Key Architectural Decisions

- The application depends on repository, processor, transaction, and log-writer ports; JDBC, PostgreSQL, and file access stay in infrastructure.
- Database-generated `SERIAL` identifiers avoid coordinating ID generation between workers.
- PostgreSQL row locking coordinates task claiming across containers; a local semaphore limits each worker's database concurrency.

## Component Relationships

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
~~~mermaid
flowchart LR
    subgraph cRuntime["Worker runtime"]
        cMain["Main"]
        cExecutor["Executor service"]
    end
    subgraph cApplication["Application"]
        cUseCase["Process task use case"]
        cProcessor["Task processor"]
        cPorts["Application ports"]
    end
    subgraph cPersistence["Persistence infrastructure"]
        cTx["Transaction manager"]
        cGate["Semaphore gate"]
        cBinder["Thread local connection binder"]
        cInputRepo["Input repository"]
        cResultRepo["Result repository"]
    end
    subgraph cLogging["File logging infrastructure"]
        cLogPort["Log writer port"]
        cLockedWriter["Locked file writer"]
        cSharedFile["Shared log file"]
    end

    cMain -->|"creates and connects"| cUseCase
    cMain -->|"starts worker threads"| cExecutor
    cExecutor -->|"invokes"| cUseCase
    cUseCase -->|"uses"| cPorts
    cUseCase -->|"transforms input"| cProcessor
    cPorts -->|"implemented by"| cInputRepo
    cPorts -->|"implemented by"| cResultRepo
    cUseCase -->|"runs short transactions"| cTx
    cTx -->|"acquires permit"| cGate
    cTx -->|"binds connection per thread"| cBinder
    cInputRepo -->|"gets current connection"| cBinder
    cResultRepo -->|"gets current connection"| cBinder
    cUseCase -->|"appends after commit"| cLogPort
    cLogPort -->|"implemented by"| cLockedWriter
    cLockedWriter -->|"locks and appends"| cSharedFile
~~~

### Component Inventory

| Component | Layer | Type | Responsibility |
|---|---|---|---|
| `Main` | Runtime | Composition root | Loads configuration and wires infrastructure, use case, and threads |
| `ProcessTaskUseCase` | Application | Use case | Claims a task, transforms it, saves its result, updates status, and logs |
| `UpperCaseProcessor` | Application | Strategy | Converts task descriptions to uppercase |
| `InputRepository` | Application | Port | Defines pending-task lookup and status updates |
| `ResultRepository` | Application | Port | Defines result persistence |
| `TransactionManager` | Application | Port | Defines transactional execution |
| `LogWriter` | Application | Port | Defines append-only logging |
| `TransactionManagerImpl` | Infrastructure | Transaction manager | Acquires a gate, manages JDBC commit/rollback, and releases connections |
| `SemaphoreTransactionGate` | Infrastructure | Gate strategy | Limits concurrent database transactions inside one worker |
| `ConnectionProviderImpl` | Infrastructure | Connection binder/provider | Makes the active transaction connection available to the current thread |
| `InputRepositoryImpl` | Infrastructure | Repository | Claims and updates input rows using SQL |
| `ResultRepositoryImpl` | Infrastructure | Repository | Inserts results and reads their generated IDs |
| `LockedFileLogWriter` | Infrastructure | Log writer | Serializes thread and process appends to the shared file |
| `DataSourceFactory` | Infrastructure | Factory | Configures and creates the HikariCP data source |
