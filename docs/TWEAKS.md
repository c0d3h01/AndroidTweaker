# Tweaks explained

What each tweak changes on your phone, and the trade-off it makes. Profiles and kernel features need **root**. Android-level features also work with **Shizuku**.

Nothing here is a universal speed-up. Kernels differ between vendors, so the engine only writes nodes your phone actually has, and reports what it changed after every apply.

## Profiles

| | CPU floor | CPU ceiling | GPU | Battery Saver |
| --- | --- | --- | --- | --- |
| **Battery** | stock minimum | ~70% of each cluster's max | ceiling ~70% | on |
| **Balanced** | stock minimum | stock maximum | stock range | off |
| **Performance** | 30% up each cluster's range | stock maximum | floor ~40%, can still idle | off |

Three rules shape these numbers:

- **Race to idle, never pin.** Performance starts bursts warm but never locks clocks at max. A core that finishes sooner sleeps sooner; a pinned core heats up and throttles below where it started.
- **Stop at the efficiency knee.** The top clock steps cost far more energy for little speed. Battery stops near 70% of *each* cluster's own max, instead of one fixed value that would pin small cores at their top step.
- **Keep thermal headroom.** Thermal limits stay in place unless you turn on the Thermal group yourself.

Targets are percentages, snapped to a step each cluster's frequency table really offers. Your CPU and GPU limits in the app replace the ceiling.

## Engine groups

Each profile runs up to 15 groups. Turn any of them off per profile; **Recommended** leaves Thermal off.

| Group | What it changes | Trade-off |
| --- | --- | --- |
| CPU | Governor, ramp-up and ramp-down delays, boost, clock bounds | Faster response costs energy |
| GPU | Max clock, power level, idle timer | Smoother frames versus idle power |
| Kernel & boost | cpufreq flags, cgroup CPU shares for visible apps, entropy, wakelocks, console logging | Effects vary by kernel |
| Scheduler | Task wake-up, migration and fairness tunables | Legacy vendor controls, often absent |
| CPU boost | Schedtune boost for top-app and foreground tasks | Responsiveness at an energy cost |
| Storage I/O | Read-ahead, queue depth, merge policy | Throughput versus latency and memory |
| Memory | Swappiness, dirty-page writeback, how readily caches are reclaimed | Depends on RAM and workload |
| Filesystem | inotify and file-lease limits | Compatibility, not speed |
| KSM | Same-page merging of identical memory | Saves RAM, costs CPU |
| Thermal | Vendor thermal limits and power-efficient workqueues | **Can raise temperature** |
| Doze timings | Earlier idle maintenance on Battery, unless you set your own timings | Background delivery may be delayed |
| Network stack | TCP timeouts and socket buffers | Bigger buffers use memory |
| Display | Touch boost, double-tap to wake, panel power hints | Faster touch costs power |
| Priorities | Nice values: UI and SurfaceFlinger up, Play services and swap down | Background work may wait longer |
| Doze & system | Battery Saver on for Battery, off for the others | Saver limits background work |

## With Core Task Optimizer

[Core Task Optimizer](https://github.com/c0d3h01/CoreTaskOptimizer) is a root module whose daemon follows the app on screen. Newer versions than 3.0.0 change none of the settings that this app changes, so you can use both. The Battery profile turns on Battery Saver, which also pauses the module's boosts.

## Features

These run independently of profiles. Turning one off undoes it.

| Feature | What it does | Needs |
| --- | --- | --- |
| Charge limit | Pauses charging at your limit and resumes 2% lower | Root |
| Charging bypass | Holds charging so the phone runs from the charger | Root |
| Temperature fuse | Holds charging while the battery is too hot | Root |
| Disable throttling | Turns off the vendor thermal service | Root |
| Doze controls | Force idle on screen off, kill background apps, auto Battery and Data Saver, idle whitelist | Shizuku or root |
| Maintenance | Free RAM, clear cache (root); clear logs, ART compilation, less debug logging, phantom-process limit | Shizuku or root |
| Bloatware | Removes apps for the main user, and restores them | Shizuku or root |
| Display | Resolution (native, 75%, 16:9) and a fixed refresh rate | Shizuku or root |
| Network | Wi-Fi awake while charging, always-on scanning | Shizuku or root |
| Per-app modes | Game performance mode for heavy apps, battery mode for light ones | Shizuku or root, Android 12+ |

Charging rules are enforced by the background monitor. Pausing it releases any hold and restores the nodes it changed. The Features tab shows when charging is held, and when a phone has no charging control the app can use.

## Smart switching

The Auto tab switches profile from what the phone is doing, then returns to yours. The first rule that matches wins:

```mermaid
flowchart TD
    heat("Battery too hot?") -->|yes| battery["Battery profile"]
    heat -->|no| low("Low battery, unplugged?")
    low -->|yes| battery
    low -->|no| app("Rule for the app on screen?")
    app -->|yes| rule["That app's rule"]
    app -->|no| night("Night hours?")
    night -->|yes| battery
    night -->|no| charging("Charging, with a profile set for it?")
    charging -->|yes| chosen["Your charging profile"]
    charging -->|no| base["Your own profile"]
```

Heat acts at once; other changes wait 10 seconds and hold for at least 30. It never changes the profile restored at boot.

An app rule can set a profile, a refresh rate and a CPU limit for one app. It starts after four seconds on screen. The engine saves your refresh rate before a rule changes it, and puts it back afterwards unless you chose another one in the meantime.

## Safety

- Before changing a setting, the engine records its original value for the current boot. A restart clears runtime tweaks.
- **Reapply on boot** can be turned off. If a boot apply doesn't finish, automatic tuning pauses until you apply a profile yourself.
- Disabling thermal limits or bypassing charging can heat your phone. Keep the temperature fuse on.
- Display overrides persist across reboots. Reset them before uninstalling.
- Every write is logged in **Settings → Logs**.

## How it's verified

`make test-engine` runs the engine on simulated phones. It checks charging, per-cluster frequency targets, priorities, features, and every value the three profiles write, compared with what the earlier shell engine wrote. These prove what the engine *requests*, not the effect on real hardware. Engine, charging and boot changes are also tested on a rooted device.
