#!/bin/sh
# Lets Bombadil (https://antithesishq.github.io/bombadil/) press everything on the setup page, in three
# window sizes at once:  run.sh http://127.0.0.1:8090/ [seconds]
# It deletes whatever it finds, so it only starts on a fresh install. Use an emulator, without internet.
url=${1:?usage: run.sh <address of a fresh install> [seconds]}; secs=${2:-60}; here=$(dirname "$0"); out=$(mktemp -d)
post() { curl -sf -m 10 -X POST "${url%/}/api/$1" -d "$2"; }
case $(curl -sf -m 10 "${url%/}/api/setup") in
  *'"fresh":true'*) ;;
  *) echo "Not a fresh install, or no answer. Clear the app's data first: this test deletes things." >&2; exit 1 ;;
esac
post setup '{}' >/dev/null
post features '{"routines":true}' >/dev/null
id=$(post members '[{"name":"Ann","color":"#4fa3e3"},{"name":"Bo","color":"#f2a93b"}]' | sed 's/.*"id":"\([^"]*\)".*/\1/')
post chores "{\"action\":\"addChore\",\"title\":\"Tidy up\",\"memberIds\":[\"$id\"],\"days\":[1,2,3,4,5,6,7]}" >/dev/null
post routines "{\"action\":\"addItem\",\"title\":\"Homework\",\"memberIds\":[\"$id\"],\"section\":\"fixed\",\"start\":\"16:00\",\"end\":\"17:00\",\"days\":[1,2,3,4,5,6,7]}" >/dev/null
post lists '{"action":"addList","name":"Groceries"}' >/dev/null
pids=
for size in 390x844 820x1180 1440x900; do
  bombadil browser test --headless --no-screenshots --width "${size%x*}" --height "${size#*x}" --time-limit "${secs}s" \
    --output-path "$out/$size.trace" "$url" "$here/page.ts" >"$out/$size.log" 2>&1 & pids="$pids $!"
done
bad=0; for p in $pids; do wait "$p" || bad=1; done
grep -H 'was violated\|^Error' "$out"/*.log | sort | uniq -c
echo "Full logs and traces: $out"; exit $bad
