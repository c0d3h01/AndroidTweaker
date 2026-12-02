#!/bin/sh
# Undo commands reach the right system tools through the real dispatcher.
set -eu
engine=$(cd app/src/main/assets/tweaker && pwd -P)
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
mkdir -p "$fixture/bin" "$fixture/engine"
cp -R "$engine/." "$fixture/engine/"
calls="$fixture/calls"
for tool in dumpsys cmd device_config settings; do
  printf '#!/bin/sh\necho "%s $*" >> "%s"\n' "$tool" "$calls" > "$fixture/bin/$tool"
  chmod +x "$fixture/bin/$tool"
done

run() { PATH="$fixture/bin:$PATH" MODDIR="$fixture/engine" sh "$fixture/engine/dispatcher.sh" "$@" >/dev/null 2>&1; }
expect() {
  grep -qxF "$1" "$calls" || { echo "Expected call: $1" >&2; cat "$calls" >&2; exit 1; }
}

run doze now
expect 'dumpsys deviceidle force-idle'

run doze unlist com.example.one com.example.two
expect 'dumpsys deviceidle whitelist -com.example.one'
expect 'dumpsys deviceidle whitelist -com.example.two'

run apps-standard com.game.one
expect 'cmd game mode standard com.game.one'

run phantom-reset
expect 'device_config delete activity_manager max_phantom_processes'

: > "$calls"
run fps 0
expect 'settings delete system peak_refresh_rate'

echo 'Feature undo commands OK'
