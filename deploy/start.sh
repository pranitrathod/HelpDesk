#!/bin/sh
set -eu
if [ -z "${SPRING_DATA_REDIS_URL:-}" ] && [ -z "${SPRING_DATA_REDIS_HOST:-}" ]; then
  redis-server --bind 127.0.0.1 --protected-mode yes --port 6379 --maxmemory 12mb --maxmemory-policy allkeys-lru --save "" --appendonly no --daemonize yes --pidfile /tmp/helpdesk-redis.pid --logfile /tmp/helpdesk-redis.log
fi
if [ -n "${HD_DATABASE_URL:-}" ]; then
  export HELPDESK_JDBC_URL="jdbc:postgresql://${HD_DATABASE_URL##*@}"
  unset HD_DATABASE_URL
fi
exec java -jar /app/app.jar
