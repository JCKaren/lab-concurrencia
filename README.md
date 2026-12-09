# Laboratorio de concurrencia

Worker Java que procesa tareas pendientes de PostgreSQL en paralelo. Docker Compose levanta la base, inicializa 300 tareas y ejecuta workers escalables. El modo seguro coordina tareas con `FOR UPDATE SKIP LOCKED` y escribe resultados en un archivo compartido con locks.

## Requisitos

- JDK 17 o superior
- Maven 3.9 o superior para compilar y probar localmente
- Docker Engine y Docker Compose v2 para ejecutar el despliegue completo

## Configuración

Desde la raíz del repositorio:

```bash
cd demo
cp .env.example .env
```

Edita `demo/.env` y define una contraseña adecuada en `DB_PASSWORD`. No subas `.env` a Git; el archivo está ignorado. La plantilla `.env.example` no contiene credenciales reales. Para ejecución local usa `DB_HOST=localhost` y el puerto host `5433`; en Docker Compose el worker se conecta internamente a `db:5432`.

Variables principales:

| Variable | Propósito |
|---|---|
| `DB_HOST`, `DB_PORT` | Host y puerto de PostgreSQL |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Base, usuario y contraseña |
| `DB_POOL_SIZE` | Máximo de conexiones del pool HikariCP por worker |
| `WORKER_THREADS` | Hilos de procesamiento por worker |
| `DB_MAX_CONCURRENT_TRANSACTIONS` | Permisos de transacción por worker |
| `SHARED_LOG_PATH` | Ruta del archivo de log |
| `USE_LOCKS` | `true` para modo seguro; `false` para el experimento sin locks |

## Compilar y ejecutar pruebas

Desde `demo/`:

```bash
mvn clean test
mvn clean package
```

El proyecto incluye pruebas unitarias del caso de uso y una prueba concurrente del escritor de archivo. El JAR ejecutable se genera en `demo/target/demo-1.0-SNAPSHOT.jar`.

## Ejecutar con Docker Compose

Desde `demo/`, con `.env` configurado:

```bash
docker compose up --build --scale worker=5
```

Compose inicia PostgreSQL, espera a que esté saludable, ejecuta `db/init.sql` y luego inicia cinco workers. El script de inicialización recrea las tablas y carga 300 tareas. Al terminar el trabajo, los workers salen con código 0; usa `docker compose ps -a` para ver también contenedores terminados.

Para detener los contenedores sin borrar el volumen de PostgreSQL, presiona `Ctrl+C` y ejecuta:

```bash
docker compose down
```

### Prueba limpia desde cero

Guarda primero cualquier evidencia que necesites. `down -v` elimina el volumen `pgdata` y los datos de PostgreSQL. El directorio `demo/shared/` es un montaje del host y **no** se borra con ese comando; el archivo de log usa append y puede conservar líneas de ejecuciones anteriores.

```bash
cd demo
docker compose down -v
mkdir -p shared
: > shared/log.txt
docker compose up --build --scale worker=5
```

La línea `: > shared/log.txt` vacía el log anterior para que la nueva evidencia no mezcle ejecuciones. Omítela si necesitas conservar ese archivo.

## Verificar resultados

En otra terminal, desde `demo/`:

```bash
docker compose ps -a
docker compose logs worker
docker compose exec db sh -lc 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT status, COUNT(*) FROM input GROUP BY status;"'
docker compose exec db sh -lc 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT COUNT(*) AS resultados, COUNT(DISTINCT input_id) AS inputs_unicos FROM result;"'
docker compose exec db sh -lc 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT worker_identifier, COUNT(*) FROM result GROUP BY worker_identifier ORDER BY worker_identifier;"'
```

En una ejecución segura completa se espera que los 300 inputs terminen en `processed`, que haya 300 resultados y 300 `input_id` distintos. El reparto por worker puede ser desigual. Las líneas de `demo/shared/log.txt` pueden intercalarse en distinto orden, pero cada línea debe permanecer completa.

Para comparar el modo inseguro, establece `USE_LOCKS=false` en `demo/.env` y realiza una ejecución controlada con datos reinicializados. Puede mostrar colisiones, errores de `UNIQUE` o tareas que queden en `in_process`; no uses ese modo como configuración normal.

## Archivos de documentación

- [Informe técnico de la Fase H](demo/INFORME_TECNICO.md)
- [Diagramas de arquitectura y componentes](.github/modernize/assessment/engines/facts/architecture-diagram.md)
- [Plantilla de variables de entorno](demo/.env.example)

## Seguridad de Git

El `.gitignore` excluye `.env` y los directorios `target/`. El archivo local `demo/.env` contiene configuración privada y nunca debe subirse. `demo/shared/log.txt` se mantiene versionado como evidencia; revisa su contenido antes de compartir el repositorio. Usa `.env.example` para documentar las variables requeridas sin publicar credenciales.
