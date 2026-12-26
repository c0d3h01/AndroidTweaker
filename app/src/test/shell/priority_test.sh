#!/bin/sh
# prioritize must reach its target once and stay there, however often it runs.
set -eu
engine=$(cd app/src/main/assets/tweaker && pwd -P)
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
SYSFS_ROOT=$fixture
MODDIR=$fixture
. "$engine/core/common.sh"

# process <pid> <nice>
process() {
  mkdir -p "$fixture/proc/$1"
  echo "$1 (a) b c) S 1 1 1 0 -1 0 0 0 0 0 1 2 3 4 20 $2 5 0 777 0" > "$fixture/proc/$1/stat"
}
nice_of() { sed 's/.*) //' "$fixture/proc/$1/stat" | cut -d' ' -f17; }
expect() { [ "$(nice_of "$1")" = "$2" ] || { echo "Priority: $1 is $(nice_of "$1"), not $2" >&2; exit 1; }; }
# Like Android's: adds to the current value.
renice() { process "$3" $(($(nice_of "$3") + $2)); }
# 14 has exited by the time it is read.
pgrep() { printf '11\n12\n13\n14\n'; }

process 11 0
process 12 -8
process 13 5
for _ in 1 2 3; do prioritize -5 any; done
expect 11 -5
expect 12 -8
expect 13 -5
for _ in 1 2 3; do prioritize 6 any; done
expect 11 6
process 11 10
prioritize 6 any
expect 11 10
echo 'Priorities OK'
