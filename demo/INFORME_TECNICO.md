# Informe técnico: laboratorio de concurrencia

## Resumen

El proyecto procesa 300 tareas de PostgreSQL con varios workers Java ejecutados en Docker Compose. En el modo seguro, `FOR UPDATE SKIP LOCKED` distribuye el trabajo; un semáforo limita transacciones por worker, y `ReentrantLock` junto con `FileChannel.lock()` protege las escrituras concurrentes al archivo compartido.

Este informe describe la implementación y la evidencia revisada hasta ahora. Las capturas de pantalla de Fase G todavía deben adjuntarse donde se indica; no se presentan como evidencia imágenes que no se han generado.

## 1. Arquitectura

### 1.1 Diagrama de contenedores

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
~~~mermaid
flowchart TD
    subgraph dCompose["Docker Compose"]
        subgraph dDatabaseService["Database service"]
            dPostgres[("PostgreSQL 16")]
        end
        subgraph dInitService["Initialization service"]
            dInit["init.sql seeds 300 tasks"]
        end
        subgraph dWorkerService["Worker service scaled to five"]
            dWorkers["Java worker containers"]
        end
        dVolume["Host directory shared"]
    end

    dInit -->|"creates schema and seed rows"| dPostgres
    dWorkers -->|"claims and completes tasks"| dPostgres
    dWorkers -->|"appends synchronized records"| dVolume
~~~

El servicio `db` persiste PostgreSQL en el volumen `pgdata`. El servicio `init` espera a que la base esté saludable y ejecuta `db/init.sql`; el servicio `worker` espera a que `init` termine exitosamente. Cada worker accede a PostgreSQL como `db:5432` y al log compartido como `/shared/log.txt`. En el host, PostgreSQL se publica como `localhost:5433`.

### 1.2 Diagrama de capas

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
~~~mermaid
flowchart TD
    subgraph lRuntime["Runtime"]
        lMain["Main and executor"]
    end
    subgraph lApplication["Application layer"]
        lUseCase["Process task use case"]
        lPorts["Repository and service ports"]
        lProcessor["Uppercase processor"]
    end
    subgraph lDomain["Domain layer"]
        lInput["Input task record"]
        lResult["Process result record"]
    end
    subgraph lInfrastructure["Infrastructure layer"]
        lConfig["Environment and database config"]
        lJdbc["JDBC repositories and transactions"]
        lLogger["Locked file writer"]
    end
    lPostgres[("PostgreSQL")]
    lShared["Shared log file"]

    lMain -->|"wires"| lUseCase
    lUseCase -->|"depends on"| lPorts
    lUseCase -->|"transforms with"| lProcessor
    lUseCase -->|"uses"| lInput
    lUseCase -->|"creates"| lResult
    lPorts -->|"implemented by"| lJdbc
    lPorts -->|"implemented by"| lLogger
    lJdbc -->|"executes SQL"| lPostgres
    lLogger -->|"appends lines"| lShared
    lConfig -->|"configures"| lJdbc
~~~

La aplicación coordina el procesamiento a través de puertos, sin depender directamente de JDBC ni del sistema de archivos. Las implementaciones concretas se conectan en `Main`.

Para el diagrama de relaciones entre componentes y el inventario completo, ver [architecture-diagram.md](../.github/modernize/assessment/engines/facts/architecture-diagram.md).

## 2. Reparto del trabajo entre contenedores

Cada hilo llama al caso de uso para reclamar una tarea. En modo seguro, el repositorio consulta la fila `pending` de menor ID con `FOR UPDATE SKIP LOCKED`, la cambia a `in_process` y confirma esa transacción corta. Si otro worker ya bloqueó una fila, PostgreSQL la omite y el worker busca otra; así se evita que los workers esperen por la misma tarea.

Después de reclamarla, el worker transforma el texto y abre una segunda transacción para insertar el resultado y cambiar el estado a `processed`. Los workers continúan hasta que no quedan filas pendientes. El reparto depende de la planificación del sistema, el número de hilos y los tiempos de ejecución, por lo que no se espera que cada contenedor procese la misma cantidad.

## 3. Mecanismos contra condiciones de carrera

### `FOR UPDATE SKIP LOCKED`

Bloquea la fila seleccionada durante la transacción de reclamación. Los demás workers omiten esa fila y pueden continuar con otra. El estado pasa a `in_process` antes del `COMMIT`, por lo que la tarea no vuelve a ser elegible como `pending`.

### `FileChannel.lock()` y `ReentrantLock`

`LockedFileLogWriter` usa dos niveles de exclusión:

- `ReentrantLock` serializa los hilos que comparten la instancia del writer dentro del mismo worker.
- `FileChannel.lock()` coordina procesos distintos que acceden al archivo compartido.

Dentro de la sección protegida se posiciona el canal al final, se escribe una línea completa, se llama a `force(true)` y se libera el lock en `finally`. El mecanismo protege la integridad de cada línea; no impone orden cronológico ni orden por ID.

### `Semaphore`

`SemaphoreTransactionGate` limita a `DB_MAX_CONCURRENT_TRANSACTIONS` las transacciones simultáneas dentro de cada proceso worker. El permiso se adquiere antes de obtener la conexión y se libera en `finally`. El semáforo no es global: con cinco contenedores y un límite de dos, el máximo teórico es diez transacciones simultáneas entre todos los workers.

### Modo de experimento sin locks

Con `USE_LOCKS=false`, el worker selecciona la consulta que no usa `FOR UPDATE SKIP LOCKED`, omite el semáforo y usa `UnlockedFileLogWriter`. La restricción `UNIQUE(input_id)` permanece activa: puede rechazar inserciones duplicadas, pero no evita por sí sola estados inconsistentes ni coordina reclamaciones.

En un experimento inseguro anterior se observó `298` inputs `processed` y `2` `in_process`, aunque existían `300` resultados distintos. Los inputs `67` y `124` tenían resultado asociado pese a seguir `in_process`. Este caso muestra que la restricción `UNIQUE` evita duplicar filas de resultado, pero no reemplaza el bloqueo de la reclamación ni vuelve atómica la operación completa.

## 4. Manejo de identificadores autoincrementales

Las tablas `input` y `result` usan columnas `SERIAL PRIMARY KEY`. PostgreSQL asigna los IDs mediante secuencias, que coordinan las solicitudes concurrentes. `ResultRepositoryImpl` usa `INSERT ... RETURNING id` para recuperar el ID generado por la base.

No se calcula el siguiente ID con `MAX(id) + 1`: dos transacciones podrían leer el mismo máximo al mismo tiempo y elegir el mismo valor. La secuencia de PostgreSQL evita esa carrera y también mantiene la generación de IDs dentro de la base de datos.

## 5. Concurrencia y transacciones de base de datos

El caso de uso utiliza dos transacciones breves por tarea:

1. Seleccionar una fila pendiente con el lock correspondiente, actualizarla a `in_process` y confirmar.
2. Insertar el resultado, actualizar el input a `processed` y confirmar.

El procesamiento de texto queda fuera de las transacciones, reduciendo el tiempo durante el que se retienen conexiones y locks. Si una operación transaccional falla, `TransactionManagerImpl` intenta `ROLLBACK`; también desasocia la conexión del `ThreadLocal` y restaura `autoCommit`. Los errores de limpieza no sustituyen la excepción original.

La restricción `UNIQUE(input_id)` sirve como defensa final frente a resultados duplicados. Sin embargo, la escritura del archivo sucede después del `COMMIT` de la base y no participa en esa transacción: si el append falla, el resultado puede estar confirmado en PostgreSQL aunque falte su línea de log.

**Limitación conocida:** no hay un proceso de recuperación o lease para filas que queden en `in_process` si un worker falla después de reclamarlas. El experimento inseguro mostró este tipo de estado. Para una versión de producción habría que definir reintentos y recuperación de tareas abandonadas.

## 6. Decisiones de diseño

- **JDBC en lugar de JPA:** permite controlar directamente `FOR UPDATE SKIP LOCKED`, `INSERT ... RETURNING`, límites transaccionales y SQL de PostgreSQL. Para este laboratorio, el acceso explícito facilita observar y explicar la concurrencia sin una capa ORM adicional.
- **Records inmutables:** `InputTask`, `ProcessResult` y `DatabaseConfig` representan datos validados e inmutables, reduciendo mutaciones accidentales entre capas.
- **`TransactionManager` con `ThreadLocal`:** cada hilo obtiene su propia conexión transaccional. `ConnectionBinder` la enlaza durante la transacción y la elimina al finalizar.
- **Repository:** `InputRepository` y `ResultRepository` separan el caso de uso de las consultas SQL.
- **Strategy:** `TaskProcessor`, `TransactionGate` y `LogWriter` permiten intercambiar el procesador, el límite de transacciones y el writer seguro/inseguro.
- **Factory:** `DataSourceFactory` encapsula la creación de `HikariDataSource`.

## 7. Resultados y evidencias

### Ejecución segura desde cero

Se ejecutó `docker compose down -v`, se vació el log anterior y luego se construyó y arrancó el despliegue con cinco réplicas. `lab-init` terminó con código 0. Las consultas SQL confirmaron 300 inputs `processed`, 300 resultados, 300 `input_id` distintos y cero duplicados. Los cinco contenedores worker terminaron con código 0; PostgreSQL quedó saludable.

El log compartido contiene 300 líneas no vacías, sin líneas malformadas ni IDs de resultado o input repetidos. Los conteos de esta ejecución fueron:

| Worker ID observado | Resultados en el log |
|---|---:|
| `454ba9b7ee79` | 48 |
| `72edc1a1b11c` | 16 |
| `a10ea7c56642` | 70 |
| `b070378e51e9` | 7 |
| `cf67e94c81e0` | 159 |
| **Total** | **300** |

El reparto desigual es normal: los workers reclaman tareas según disponibilidad y planificación. Los workers emiten un aviso no fatal de SLF4J porque no hay un proveedor de logging configurado; aun así, todos procesaron tareas y terminaron correctamente. El log se abre en modo append, así que para una nueva captura debe comprobarse que no mezcle ejecuciones anteriores. La evidencia de log revisada corresponde a [shared/log.txt](./shared/log.txt).

También se ejecutó `mvn clean test`: cinco pruebas pasaron, incluyendo las pruebas del procesador, el flujo del caso de uso y escrituras concurrentes al archivo. `docker compose config --quiet` también pasó.

### Evidencias fotográficas

Las capturas se guardaron en formato JPEG. La captura 03 reúne en una sola imagen la consulta de resultados y el reparto por worker, por lo que no se requiere una captura separada para el reparto. La imagen de verificación adicional se usa para la evidencia del modo inseguro.

| Evidencia | Archivo | Qué muestra |
|---|---|---|
| Cinco workers activos | [01-compose-ps.jpeg](../evidencias/01-compose-ps.jpeg) | `docker compose ps` con cinco réplicas worker ejecutándose |
| Logs de workers | [02-compose-logs.jpeg](../evidencias/02-compose-logs.jpeg) | salida de Compose y resúmenes de los workers |
| Resultados y reparto SQL | [03-resultados.jpeg](../evidencias/03-resultados.jpeg) | consultas SQL, 300 procesados, 300 resultados únicos, 0 duplicados y conteo por worker |
| Resultado de los procesos terminados | [04-verificacion.jpeg](../evidencias/04-verificacion.jpeg) | estado observado con `USE_LOCKS=true`: 300 procesados y 0 `in_process` |
| Archivo compartido | [05-shared-log.jpeg](../evidencias/05-shared-log.jpeg) | líneas completas e intercaladas del log |
| Errores de clave única | [06-use-locks-false.jpeg](../evidencias/06-use-locks-false.jpeg) | errores `uq_result_input` al competir varios workers |
| Detalle del estado inconsistente | [07-use-locks-false2.jpeg](../evidencias/07-use-locks-false2.jpeg) | consulta que muestra 298 inputs procesados y 2 `in_process` |

El experimento inseguro se realizó con **tres procesos worker ejecutados simultáneamente desde terminal**, usando `USE_LOCKS=false`; no se ejecutó mediante `docker compose`. Esta evidencia demuestra el efecto de quitar los locks bajo concurrencia local entre procesos, pero no debe describirse como una ejecución de tres contenedores Docker.

No es necesario repetirlo ni modificar `.env` para que la evidencia sea válida. Si se quisiera repetir exactamente ese experimento, cada proceso debe recibir `USE_LOCKS=false` y un `WORKER_ID` distinto; la variable de entorno explícita sobrescribe el valor de `.env`. La ejecución segura de cinco contenedores con Compose es un experimento separado y se documenta como tal.

Consultas para obtener las verificaciones SQL:

```sql
SELECT status, COUNT(*) FROM input GROUP BY status;

SELECT COUNT(*) AS resultados,
       COUNT(DISTINCT input_id) AS inputs_unicos,
       COUNT(*) - COUNT(DISTINCT input_id) AS duplicados
FROM result;

SELECT worker_identifier, COUNT(*)
FROM result
GROUP BY worker_identifier
ORDER BY worker_identifier;
```

## 8. Dificultades encontradas

- **Conflicto del puerto 5432:** ya había un servicio PostgreSQL local usando el puerto por defecto. Compose publica el contenedor en el puerto host `5433`, mientras que la comunicación interna entre contenedores continúa usando `db:5432`.
- **Typo en el estado pendiente:** una escritura incorrecta de `pending` impedía que la consulta encontrara tareas. Se mantuvo un valor único consistente para el estado y la consulta SQL.
- **Responsabilidad del repositorio:** el acceso a inputs y resultados se separó en `InputRepositoryImpl` y `ResultRepositoryImpl`, evitando concentrar responsabilidades distintas en una sola clase.
- **Lectura de `.env`:** Java no carga ese archivo automáticamente. `EnvironmentConfig` lee `.env` en ejecución local y da prioridad a las variables del proceso; Compose inyecta sus variables usando `env_file`.
- **Errores `UNIQUE` en el modo inseguro:** quitar el lock permite que workers compitan por la misma tarea. La restricción única detecta la inserción duplicada y produce un error visible, pero no repara por sí misma el estado del input.
- **Orden del log:** las líneas se escriben en el orden en que los hilos consiguen el lock, no necesariamente en orden de ID. La protección evita mezclar líneas, no ordena tareas.

## 9. Validación técnica reproducible

Desde el directorio `demo/`:

```bash
mvn clean test
docker compose config --quiet
docker compose down -v
docker compose up --build --scale worker=5
```

Guardar primero las evidencias: `docker compose down -v` elimina el volumen de PostgreSQL y `init.sql` vuelve a crear las tablas y las 300 tareas. El directorio compartido del host no se elimina automáticamente; limpiar su log solo después de conservar la evidencia anterior.

## 10. Conclusión

El modo seguro combina coordinación de filas en PostgreSQL con límites de concurrencia por worker y exclusión mutua sobre el log compartido. La prueba automatizada valida las transformaciones, el flujo de aplicación y la integridad de escrituras entre hilos. La comparación con el modo inseguro demuestra que la restricción `UNIQUE` es una última defensa, no un sustituto de la reclamación atómica de tareas.
