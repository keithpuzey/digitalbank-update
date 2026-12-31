#!/bin/sh
# Helpers for the demo control panel API. Usage:
#   BASE=https://app.dbankdemo.com/bank ADMIN=ksmith@demo.io PASS='...' ./controls.sh preset surge
#   ./controls.sh preset clean
#   ./controls.sh demo events '{"capacity":25,"latencyMs":400}'
#   ./controls.sh service payments '{"mode":"EXTERNAL","baseUrl":"https://my-virtual-service.example.com"}'
#   ./controls.sh state | calls
BASE="${BASE:-https://localhost:8443/bank}"
ADMIN="${ADMIN:-ksmith@demo.io}"
PASS="${PASS:-Demo123!}"
TOKEN=$(curl -sk -X POST "$BASE/api/v1/auth" -H 'Content-Type: application/json' -d "{\"username\":\"$ADMIN\",\"password\":\"$PASS\"}" | sed -n 's/.*"authToken":"\([^"]*\)".*/\1/p')
[ -z "$TOKEN" ] && { echo "Could not sign in as $ADMIN"; exit 1; }
H="Authorization: Bearer $TOKEN"
case "$1" in
  preset)  curl -sk -X POST "$BASE/api/v1/demo-controls/presets/$2" -H "$H" -o /dev/null -w "preset $2: HTTP %{http_code}\n" ;;
  demo)    curl -sk -X PUT "$BASE/api/v1/demo-controls/demos/$2" -H "$H" -H 'Content-Type: application/json' -d "$3" -o /dev/null -w "demo $2: HTTP %{http_code}\n" ;;
  service) curl -sk -X PUT "$BASE/api/v1/demo-controls/services/$2" -H "$H" -H 'Content-Type: application/json' -d "$3" -o /dev/null -w "service $2: HTTP %{http_code}\n" ;;
  state)   curl -sk "$BASE/api/v1/demo-controls" -H "$H" ;;
  calls)   curl -sk "$BASE/api/v1/demo-controls/calls" -H "$H" ;;
  *) echo "usage: controls.sh preset|demo|service|state|calls ..."; exit 2 ;;
esac
