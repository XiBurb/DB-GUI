#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
app="$PWD/release/macos/SchoolJournal.app"
if [[ ! -d "$app" ]]; then echo 'Распакуйте полную сборку для macOS Apple Silicon.' >&2; exit 1; fi
if ! docker info >/dev/null 2>&1; then echo 'Для демобазы запустите Docker Desktop и повторите команду.' >&2; exit 1; fi
umask 077
report=false
db_only=false
for arg in "$@"; do
  case "$arg" in
    --report) report=true ;;
    --db-only) db_only=true ;;
    *) echo 'Параметры запуска: --report, --db-only' >&2; exit 2 ;;
  esac
done
compose=(docker compose)
psql_args=(-q -X -v ON_ERROR_STOP=1 -U journal_setup -d school_journal)
state=.local
if "$report"; then
  project="school-journal-report-$(openssl rand -hex 6)"
  state=".local/$project"
  compose+=(-p "$project")
  export JOURNAL_PG_PORT=0
  psql_args+=(-v report=1)
  echo "Отдельный стенд: $project"
  echo "После съёмки удалить этот стенд: docker compose -p $project down --volumes"
fi
mkdir -p "$state"
export JOURNAL_BOOTSTRAP_FILE="$state/db-admin.txt"
if [[ ! -s "$JOURNAL_BOOTSTRAP_FILE" ]]; then openssl rand -base64 32 > "$JOURNAL_BOOTSTRAP_FILE"; fi
"${compose[@]}" up -d --wait --wait-timeout 180
echo 'Учебные логины и начальные пароли выводятся при первом запуске. Скопируйте пароль своего профиля.'
"${compose[@]}" exec -T postgres psql "${psql_args[@]}" -f /journal-db/demo-passwords.sql
if "$report"; then
  address=$("${compose[@]}" port postgres 5432)
  printf 'host=127.0.0.1\nport=%s\ndatabase=school_journal\nsslmode=prefer\n' "${address##*:}" > "$state/journal.properties"
  "${compose[@]}" cp postgres:/tmp/journal-first-start.txt "$state/first-start.txt"
  echo "Подключение к PostgreSQL: $address"
  echo "Для скриншота откройте в VS Code файл $state/first-start.txt"
  echo "Проверка контейнера: docker compose -p $project ps"
  echo "Вход учителя в psql: docker compose -p $project exec postgres psql -h 127.0.0.1 -U lr5_teacher_user -d school_journal -W"
  if ! "$db_only"; then
    export JOURNAL_CONFIG="$PWD/$state/journal.properties"
    nohup "$app/Contents/MacOS/SchoolJournal" </dev/null >"$state/client.log" 2>&1 &
    echo "Процесс окна отчётного стенда: $!"
  fi
elif ! "$db_only"; then
  open "$app"
fi
