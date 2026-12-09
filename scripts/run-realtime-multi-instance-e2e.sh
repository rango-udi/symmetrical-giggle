#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
COMPOSE_FILE="$BACKEND_DIR/docker-compose.yml"
ENV_FILE="$BACKEND_DIR/.env"
LOG_DIR="$BACKEND_DIR/build/multi-instance-e2e"
FIRST_PID=""
SECOND_PID=""
COMPOSE_STARTED=false
EXIT_CODE=0

usage() {
  cat <<'EOF'
Usage: bash scripts/run-realtime-multi-instance-e2e.sh [options]

Options:
  --timeout SECONDS   Maximum startup wait for each Backend process (default: 180)
  --help              Show this help

The script starts shared Docker infrastructure, builds the Backend, starts two
independent Backend JVM processes with distinct RabbitMQ instance IDs, runs the
multi-process Realtime E2E test, and stops only the processes it started.
Docker volumes are preserved.
EOF
}

TIMEOUT_SECONDS="${REALTIME_E2E_TIMEOUT_SECONDS:-180}"
while (($#)); do
  case "$1" in
    --timeout)
      (($# >= 2)) || { echo "Missing value for --timeout" >&2; exit 2; }
      TIMEOUT_SECONDS="$2"
      shift 2
      ;;
    --help|-h)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

if [[ ! -f "$ENV_FILE" ]]; then
  cp "$BACKEND_DIR/.env.template" "$ENV_FILE"
  echo "Created backend/.env from the repository template."
fi

set -a
# The local environment file is maintained by the repository owner.
# shellcheck disable=SC1091
source "$ENV_FILE"
set +a

: "${JWT_SECRET:?Set JWT_SECRET in backend/.env before running the multi-instance E2E suite}"
: "${SPRING_DATASOURCE_PASSWORD:=${POSTGRES_PASSWORD:-}}"
: "${SPRING_DATASOURCE_USERNAME:=${POSTGRES_USER:-appuser}}"
: "${SPRING_DATASOURCE_URL:=jdbc:postgresql://localhost:${POSTGRES_PORT:-5432}/${POSTGRES_DB:-myapp}}"
: "${SPRING_RABBITMQ_HOST:=localhost}"
: "${SPRING_RABBITMQ_PORT:=5672}"
: "${SPRING_RABBITMQ_USERNAME:=${RABBITMQ_DEFAULT_USER:-guest}}"
: "${SPRING_RABBITMQ_PASSWORD:=${RABBITMQ_DEFAULT_PASS:-guest}}"
: "${BACKEND_PORT:=8081}"
: "${REALTIME_SECOND_BACKEND_PORT:=8082}"
: "${REALTIME_FIRST_INSTANCE_ID:=realtime-e2e-a}"
: "${REALTIME_SECOND_INSTANCE_ID:=realtime-e2e-b}"
: "${APP_REALTIME_BROKER_ENABLED:=true}"
: "${SPRING_PROFILES_ACTIVE:=local}"

export SPRING_DATASOURCE_PASSWORD SPRING_DATASOURCE_USERNAME SPRING_DATASOURCE_URL
export SPRING_MAIL_HOST="${SPRING_MAIL_HOST:-localhost}"
export SPRING_MAIL_PORT="${SPRING_MAIL_PORT:-1025}"
export SPRING_MAIL_AUTH="${SPRING_MAIL_AUTH:-false}"
export SPRING_MAIL_STARTTLS_ENABLE="${SPRING_MAIL_STARTTLS_ENABLE:-false}"
export SPRING_MAIL_STARTTLS_REQUIRED="${SPRING_MAIL_STARTTLS_REQUIRED:-false}"
export SPRING_RABBITMQ_HOST SPRING_RABBITMQ_PORT SPRING_RABBITMQ_USERNAME SPRING_RABBITMQ_PASSWORD
export APP_REALTIME_BROKER_ENABLED SPRING_PROFILES_ACTIVE

mkdir -p "$LOG_DIR"
rm -f "$LOG_DIR/backend-a.log" "$LOG_DIR/backend-b.log"
cleanup() {
  local status=$?
  trap - EXIT INT TERM
  if [[ -n "$SECOND_PID" ]] && kill -0 "$SECOND_PID" 2>/dev/null; then
    kill "$SECOND_PID" 2>/dev/null || true
    wait "$SECOND_PID" 2>/dev/null || true
  fi
  if [[ -n "$FIRST_PID" ]] && kill -0 "$FIRST_PID" 2>/dev/null; then
    kill "$FIRST_PID" 2>/dev/null || true
    wait "$FIRST_PID" 2>/dev/null || true
  fi
  if [[ "$COMPOSE_STARTED" == true ]]; then
    docker compose -f "$COMPOSE_FILE" stop >/dev/null 2>&1 || true
  fi
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

echo "Validating Docker Compose configuration..."
docker compose -f "$COMPOSE_FILE" config --quiet

echo "Starting shared PostgreSQL, RabbitMQ, Redis, Elasticsearch and Mailpit services..."
docker compose -f "$COMPOSE_FILE" up -d
COMPOSE_STARTED=true

echo "Building Backend application..."
(
  cd "$BACKEND_DIR"
  ./gradlew --no-daemon bootJar
)

shopt -s nullglob
jars=("$BACKEND_DIR"/build/libs/*.jar)
boot_jars=()
for jar in "${jars[@]}"; do
  [[ "$jar" == *-plain.jar ]] || boot_jars+=("$jar")
done
shopt -u nullglob
if (("${#boot_jars[@]}" != 1)); then
  echo "Expected exactly one executable Backend JAR; found ${#boot_jars[@]}." >&2
  exit 1
fi
BACKEND_JAR="${boot_jars[0]}"

FIRST_BACKEND_PORT="$BACKEND_PORT"
export APP_REALTIME_BROKER_INSTANCE_ID="$REALTIME_FIRST_INSTANCE_ID"
export BACKEND_PORT
echo "Starting first Backend process on port $BACKEND_PORT..."
java -jar "$BACKEND_JAR" >"$LOG_DIR/backend-a.log" 2>&1 &
FIRST_PID=$!

export APP_REALTIME_BROKER_INSTANCE_ID="$REALTIME_SECOND_INSTANCE_ID"
export BACKEND_PORT="$REALTIME_SECOND_BACKEND_PORT"
echo "Starting second Backend process on port $BACKEND_PORT..."
java -jar "$BACKEND_JAR" >"$LOG_DIR/backend-b.log" 2>&1 &
SECOND_PID=$!

wait_for_backend() {
  local port="$1"
  local pid="$2"
  local label="$3"
  local deadline=$((SECONDS + TIMEOUT_SECONDS))
  until curl --silent --fail "http://localhost:$port/actuator/health" >/dev/null; do
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "$label Backend process exited before becoming healthy." >&2
      return 1
    fi
    if ((SECONDS >= deadline)); then
      echo "$label Backend did not become healthy within $TIMEOUT_SECONDS seconds." >&2
      return 1
    fi
    sleep 2
  done
  echo "$label Backend is healthy on port $port."
}

wait_for_backend "$FIRST_BACKEND_PORT" "$FIRST_PID" "First"
wait_for_backend "$REALTIME_SECOND_BACKEND_PORT" "$SECOND_PID" "Second"

export BASE_URL="http://localhost:$FIRST_BACKEND_PORT"
export REALTIME_SECOND_BASE_URL="http://localhost:$REALTIME_SECOND_BACKEND_PORT"
export MAILPIT_API_URL="${MAILPIT_API_URL:-http://localhost:8025}"

echo "Running cross-process Realtime verification..."
(
  cd "$BACKEND_DIR"
  ./gradlew --no-daemon e2eTest --tests com.ec.chat_backend.e2e.RealtimeMultiInstanceEndToEndTests
)

echo "Multi-process Realtime E2E verification succeeded."
