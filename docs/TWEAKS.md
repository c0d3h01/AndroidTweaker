# Tweaks explained

What each tweak changes on your phone, and the trade-off it makes. Profiles and kernel features need **root**. Android-level features also work with **Shizuku**.

Nothing here is a universal speed-up. Kernels differ between vendors, so the engine only writes nodes your phone actually has, and reports what it changed after every apply.

## Profiles

| | CPU floor | CPU ceiling | GPU | Battery Saver |
| --- | --- | --- | --- | --- |
| **Battery** | stock minimum | ~70% of each cluster's max | ceiling ~70% | on |
| **Balanced** | stock minimum | stock maximum | stock range | off |
| **Performance** | 30% up each cluster's range | stock maximum | floor ~40%, can still idle | off |
| **Gaming** | stock maximum | stock maximum | held at maximum | off |

Three rules shape the first three; Gaming breaks them on purpose:

- **Race to idle, never pin.** Performance starts bursts warm but never locks clocks at max. A core that finishes sooner sleeps sooner; a pinned core heats up and throttles below where it started.
- **Stop at the efficiency knee.** The top clock steps cost far more energy for little speed. Battery stops near 70% of *each* cluster's own max, instead of one fixed value that would pin small cores at their top step.
- **Keep thermal headroom.** Thermal limits stay in place unless you turn on the Thermal group yourself.

Targets are percentages, snapped to a step each cluster's frequency table really offers. Your CPU and GPU limits in the app replace the ceiling.

### CPU governor

The governor decides how fast the CPU changes speed within those limits. **Tweaks → Advanced → CPU governor** lists the ones your kernel offers, and each profile has its own choice:

- **Default** keeps a vendor's own governor, such as `walt` or `sched_pixel`. Otherwise it uses `schedutil`, or `interactive` on older kernels.
- **`performance`** holds the highest speed the profile allows and heats the phone. **`powersave`** holds the lowest and makes it slow.
- A CPU cluster that lacks your pick uses its default.

The choice works while the profile's CPU group is on. If you then apply a profile with that group off, the governor stays until a restart or until you apply a profile with the group on.

### Gaming

Gaming starts from Performance and holds full speed for as long as it is applied, even when the phone gets hot:

- **CPU.** Every cluster stays at its maximum and the kernel can't park cores. On kernels with `sched_boost`, tasks move to the big cores.
- **GPU.** The clock stays at its maximum. Adreno GPUs also stay powered between frames.
- **Memory bus.** The memory and cache buses stay at full speed on Qualcomm phones, and on others that show them in `devfreq`.
- **Storage.** UFS storage doesn't slow its clock between requests.
- **Memory.** No page merging, and no tidying in advance, both of which take CPU time during a game. Old kernels with their own low-memory killer close background apps earlier.
- **Heat.** The vendor's thermal services stop. They are what slows a phone down when it feels warm.

The kernel's own thermal zones stay on, because they also shut an overheating phone down. **Tweaks → Heat → Disable throttling** turns those off too. Some chips and vendor firmware also limit speed on their own, and no app can change that.

Expect heat and a fast battery drain, also with the screen off. A phone that reaches its hardware limit can end up slower than with Performance. Switch back after playing, or let an [app rule](#automatic) apply Gaming only while the game is open. If you turned on the heat guard, it still switches to Battery. Your CPU and GPU limits still count. Applying another profile releases the held speeds and restarts the thermal services, even if that profile has those groups off.

## Engine groups

Each profile runs up to 15 groups. Turn any of them off per profile; **Recommended** leaves Thermal off. Each group is a shell script that you can edit, and you can [add your own](SCRIPTS.md).

| Group | What it changes | Trade-off |
| --- | --- | --- |
| CPU | Governor (your pick; otherwise a vendor's own one stays), ramp-up and ramp-down delays, boost, clock bounds | Faster response costs energy |
| GPU | Clock bounds on Adreno, Mali, Tensor and Exynos; power level and idle timer on Adreno | Smoother frames versus idle power |
| Kernel & boost | cpufreq flags, fewer cgroup CPU shares for background apps, entropy, wakelocks, console logging | Effects vary by kernel |
| Scheduler | Task wake-up, migration and fairness tunables | Legacy vendor controls, often absent |
| CPU boost | Schedtune boost for top-app and foreground tasks; on newer kernels, uclamp for top-app in Performance and Gaming | Responsiveness at an energy cost |
| Storage I/O | Read-ahead, queue depth, request handling | Throughput versus latency and memory |
| Memory | Swappiness, dirty-page writeback, how readily caches are reclaimed | Depends on RAM and workload |
| Filesystem | inotify and file-lease limits | Compatibility, not speed |
| KSM | Same-page merging of identical memory | Saves RAM, costs CPU |
| Thermal | Vendor thermal limits, thermal services in Gaming, and power-efficient workqueues | **Can raise temperature** |
| Doze timings | Earlier idle maintenance on Battery, unless you set your own timings | Background delivery may be delayed |
| Network stack | TCP timeouts and socket buffers, never below the phone's own | Bigger buffers use memory |
| Display | Touch boost, panel power hints | Faster touch costs power |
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
| Heat → Disable throttling | Turns off the vendor thermal service | Root |
| Lock MediaTek GPU in Gaming | Fixes the GPU at its top speed while Gaming runs. Older drivers then ignore their heat and battery power limits | Root |
| Standby | Force idle on screen off, kill background apps, auto Battery and Data Saver, idle whitelist; [sleeping apps](#sleeping-apps) | Shizuku or root |
| Clean up | Free RAM, clear cache, trim storage (root); close background apps, clear logs, ART compilation, less debug logging, phantom-process limit | Shizuku or root |
| When memory runs low | Tells `lmkd`, the service that ends background apps, to act later or sooner. Doubles or halves your phone's own limits; stays after a restart until you turn it off | Shizuku or root, Android 12L+ |
| Remove apps | Removes apps for the main user, and restores them | Shizuku or root |
| Display | Resolution (native, 75%, 16:9), a fixed refresh rate and double-tap to wake | Shizuku or root |
| Network | Wi-Fi awake while charging, always-on scanning | Shizuku or root |
| App modes | Game performance mode for heavy apps, battery mode for light ones. Works only for apps that Android lists as supporting it; the page shows what each app got. Games without a performance mode can run at 70% of the resolution instead (Android 14+, and some phones ignore it) | Shizuku or root, Android 12+ |

Charging rules are enforced by the background monitor. Pausing it releases any hold and restores the nodes it changed. **Tweaks → Charging** shows when charging is held, and when a phone has no charging control the app can use. It tries the standard controls first, then those of single vendors. A vendor control that something else already changed, such as Android's own charge limit on a Pixel, is left alone.

## Sleeping apps

**Tweaks → Standby → Put them to sleep for me** finds apps that drain the battery while you don't use the phone. Android counts what each app uses; the app reads that when the screen turns off and again when it turns on after 20 minutes or more, so the time with an app open never counts.

| | What it means | How it starts | How it ends |
| --- | --- | --- | --- |
| Sleep | Android's *rare* standby bucket: background work runs rarely, messages can be late | By itself, when an app uses more than it may, or with a tap | Open the app, or tap Wake. One you put to sleep yourself stays until Wake |
| Deep sleep | Android's *restricted* bucket (Android 11+), and the app is stopped: nothing runs and no messages arrive | Only with a tap. Offered for apps you didn't open for 14 days | Open the app, or tap Wake |

An app may use 1% of the battery in 24 hours, and 1% more for each of the last seven days on which you opened it. The same goes for keeping the phone awake: 30 minutes, and 30 more for each day. Use during music, calls and navigation doesn't count.

These never sleep: the apps for calls and text messages, the home screen, keyboards, alarm clocks, VPNs, the live wallpaper, apps with accessibility, notification or device admin access, Shizuku, and the apps you keep awake. Android's own apps sleep only when you choose it. Turning the switch off wakes the apps that were put to sleep for you.

## Automatic

**Tweaks → Automatic** changes the profile from what the phone is doing, then returns to yours. The first rule that matches wins:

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
    charging -->|no| last("Battery won't last until the time you chose?")
    last -->|yes| battery
    last -->|no| fits("Detection on, and the app works the phone hard or is for video?")
    fits -->|yes| found["Performance or Battery"]
    fits -->|no| base["Your own profile"]
```

Heat acts at once; other changes wait 10 seconds and hold for at least 30. It never changes the profile restored at boot.

An app rule can set a profile, a refresh rate and a CPU limit for one app. It starts after four seconds on screen. The engine saves your refresh rate before a rule changes it, and puts it back afterwards unless you chose another one in the meantime.

**If it won't last until** a time, Automatic uses Battery. It compares the battery level with your usual drain: the measured rates with the screen on and off, mixed as in your last discharges. Once it starts saving, it goes on until you plug in or the time comes, because saving itself makes the drain look smaller. It looks at most 18 hours ahead, and does nothing until both rates are known.

**In other apps, use what fits them** finds the profile for apps without a rule. It is off until you turn it on. While you use an app, Automatic measures the GPU, the CPU and the frame rate for one to five minutes. An app that works the phone hard then gets Performance, a light video app gets Battery, and any other keeps your profile. It never picks Gaming, because that profile stops the phone's own heat limits.

Many apps tell Android what they are. For the others, a small model guesses from how they use the phone. It starts from estimates and learns on your phone only. It can be wrong, and a busy background app can make an app look more demanding than it is: **App rules** shows what it found, and a rule of yours always wins. Each app is measured again after 30 days.

## Safety

- Before changing a setting, the engine records its original value for the current boot. A restart clears runtime tweaks.
- **Reapply on boot** can be turned off. If a boot apply doesn't finish, automatic tuning pauses until you apply a profile yourself.
- Disabling thermal limits or bypassing charging can heat your phone. Keep the temperature fuse on.
- Display overrides persist across reboots. Reset them before uninstalling.
- Every write is logged in **Settings → Logs**.

## How it's verified

`make test-engine` runs the engine on simulated phones. It checks charging, per-cluster frequency targets, priorities, features, and every value that Battery, Balanced and Performance write, compared with what the earlier shell engine wrote, except for changes made on purpose. It also checks that nothing of Gaming is left after another profile. These prove what the engine *requests*, not the effect on real hardware. Pull requests that change the engine, charging or boot say whether they were tested on a rooted device.
