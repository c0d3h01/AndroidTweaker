# Bundled tweak engine

The engine has three source folders and one entry point. Each profile owns its actual tweak commands, so a contributor can read a mode from top to bottom without following a value table through separate modules.

```text
tweaker/
├── dispatcher.sh          # Load dependencies and route app commands
├── core/
│   ├── common.sh          # Safe writes, root/group gates, configuration, logging
│   ├── detect.sh          # CPU/GPU capabilities and frequency limits
│   ├── freq.sh            # Per-cluster frequency targets snapped to real steps
│   └── notify.sh          # Notifications
├── profiles/
│   ├── battery.sh         # Direct battery-mode operations
│   ├── balanced.sh        # Direct balanced-mode operations
│   └── performance.sh     # Direct performance-mode operations
└── actions/
    ├── apps.sh            # App game-mode and package operations
    ├── charging.sh        # Monitor-owned charging holds and restoration
    ├── cleanup.sh         # RAM, cache, logs and runtime cleanup
    ├── display.sh         # Resolution and refresh-rate commands
    ├── doze.sh            # Idle whitelist and screen-off forced idle
    ├── maintenance.sh     # Storage trim and dexopt properties
    ├── network.sh         # Android network feature switches
    └── thermal.sh         # Explicit thermal-service switch
```

## Reading and editing a profile

The dispatcher detects hardware, sources the selected profile and calls its `apply_profile` function. That function loads saved overrides, then runs the actual node writes and Android commands in commented sections. There is no shared profile pipeline and no separate tuning implementation tree.

Each `if want cpu`, `if want gpu`, etc. preserves the app's group selection and root restrictions. Missing nodes are skipped by the shared `write` helper. Frequency limits come from hardware detection; CPU values use kHz and GPU values use Hz. Comments explain the mechanism, intended tradeoff and vendor limitations instead of promising universal improvements.

## Frequency targets

Every CPU cluster (cpufreq policy) and the GPU have their own frequency table, so profiles ask for targets as percentages and `core/freq.sh` turns them into a step each table actually offers:

| Mode | CPU floor | CPU ceiling | GPU |
| --- | --- | --- | --- |
| Battery | stock minimum | 70% of each cluster's maximum | ceiling 70% |
| Balanced | stock minimum | stock maximum | stock range |
| Performance | 30% of each cluster's range above its minimum | stock maximum | floor 40%, may still nap |

The design rules behind those numbers:

- **Race to idle, never pin.** Performance raises the floor so a burst starts warm, but min never equals max: a core that finishes sooner sleeps sooner, and a pinned core heats up and then throttles below where it started.
- **Efficiency knee.** Energy per instruction rises steeply in the top steps of a cluster (voltage squared), so Battery stops near 70% of each cluster's maximum rather than at one shared absolute value that would pin little cores at their top step.
- **Thermal headroom is a resource.** The GPU keeps napping and the kernel's thermal limits stay in place by default; thermal changes are an opt-in group.
- **Ordering.** The kernel rejects `min > max`, so writes are ordered around the current maximum.

`apply_cpu_bounds <floor%> <ceil%>` applies this per cluster. `CPU_CEILING_PCT` (the app's CPU limit) replaces the ceiling. The legacy absolute overrides `CPU_MAX_FREQ` and `CPU_MIN_FREQ` still work and are clamped and snapped per cluster. `cpu_boost_map` and `cluster_freq` build input-boost values from each CPU's own table.

## Stock snapshot, restore and summary

Before a kernel setting changes, `write` requires a readable value and records the first observed value in the boot-scoped `custom/kernel.snapshot`. The legacy snapshot is kept separately. One-shot cache and memory operations have no setting to record. The legacy `stock restore` command exits with an error before the engine dispatches any writes. Existing snapshots remain in app storage. Each apply ends with a measured line, `summary: written=N unchanged=N missing=N failed=N`, which the app shows after applying.

## Saved overrides

A write such as `write "${_cpu}schedutil/up_rate_limit_us" "${CPU_SU_UP-8000}"` directly shows the Battery default and retains the existing saved override. `${NAME-default}` is POSIX shell syntax: use NAME when set, otherwise use the inline default. An explicitly empty override remains empty where the old engine allowed that. These names remain compatible with the app's profile editor and `custom/*.conf` files.

The three files deliberately repeat their actual commands so each mode is readable on its own. A fix to shared hardware handling must be checked in all three profiles. Common I/O safety and capability detection remain in `core/` rather than being copied.

## Separate actions and runtime data

Global feature switches and one-shot commands live under `actions/`; profile-specific operations live in the profile itself. The existing `misc` command invokes `actions/maintenance.sh`. Command arguments, configuration names, charging restoration state and `tweaks.log` are preserved.

Root uses the extracted app-private tree. ADB Shizuku stages the same tree in a temporary directory. Bumping `TweakEngine.ENGINE_VERSION` (currently 13) refreshes installed scripts. Thermal changes are opt-in and can increase temperature; node availability and actual benefits remain device-specific.

## Verification

`make test-shell` checks syntax recursively, simulated charging, per-cluster frequency targets and legacy restore rejection on a three-cluster fixture (`freq_test.sh`), dispatcher loading from a path with spaces, and all three profiles against recorded pre-rewrite command traces. Profile traces cover defaults, saved overrides and disabled groups with representative simulated kernel nodes. They do not establish physical-device performance or root/Shizuku behavior. Run `make check` for JVM tests as well.
