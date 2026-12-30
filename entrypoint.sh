#!/bin/sh
set -e
if [ -z "$SPRING_DATASOURCE_URL" ] && [ -n "$DATABASE_URL" ]; then
  cleaned="${DATABASE_URL#postgres://}"
  cleaned="${cleaned#postgresql://}"
  userinfo="${cleaned%%@*}"
  hostpath="${cleaned#*@}"
  export SPRING_DATASOURCE_USERNAME="${userinfo%%:*}"
  export SPRING_DATASOURCE_PASSWORD="${userinfo#*:}"
  export SPRING_DATASOURCE_URL="jdbc:postgresql://${hostpath}"
fi
exec java ${JAVA_OPTS:--Xmx384m} -jar /app/app.jar
