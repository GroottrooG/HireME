#!/usr/bin/env bash
# Puts one made-up match on the LOCAL stack's "matches" topic, so a running notifier sends an alert (KAN-22).
# Needs: the local stack up, the schemas registered, and the notifier running with a test bot's token.
#
#   ./infra/send-test-alert.sh <user id>
set -euo pipefail

user="${1:-}"
if [[ ! "$user" =~ ^[0-9a-f-]{36}$ ]]; then
    echo "Usage: $0 <user id>    (the _id in the users collection, after sending /start to the bot)" >&2
    exit 1
fi

compose="$(dirname "$0")/docker-compose.yml"
now="$(date +%s)000"
schema_id=$(curl -fsS http://localhost:8081/subjects/matches-value/versions/latest | grep -oE '"id":[0-9]+' | cut -d: -f2)

# The time is in the fingerprint, so each run is a new job: the notifier never sends the same one twice.
match='{"chatId":0,"userId":{"string":"'$user'"},"fingerprint":"test-'$now'","companyId":"groww.in","title":"Test Java Developer"'
match+=',"locations":["Pune"],"url":"https://example.com/","firstSeenAt":'$now',"postedAt":null}'

options=(--bootstrap-server kafka:29092 --topic matches)
options+=(--property schema.registry.url=http://localhost:8081)
options+=(--property "value.schema.id=$schema_id" --property auto.register=false)

if ! log=$(docker compose -f "$compose" exec -T schema-registry kafka-avro-console-producer "${options[@]}" <<< "$match" 2>&1); then
    echo "$log" >&2
    exit 1
fi
# The producer can report a failed send and still exit with 0.
if grep -qE "ERROR|Exception" <<< "$log"; then
    echo "$log" >&2
    exit 1
fi
echo "Sent test-$now to the matches topic."
