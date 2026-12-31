# Tweak scripts

Every tweak of a mode, and every clean-up job, is a plain shell script in [`engine/scripts/tweaks`](../engine/scripts/tweaks). In the app they are under **Tweaks → Scripts**, where you can read and edit them, restore the original, and add your own.

## A first script

```sh
#!/system/bin/sh
# name: Less swapping
# about: Keeps apps in memory for longer before they are compressed.

write /proc/sys/vm/swappiness 40
log "Swappiness is now $(get /proc/sys/vm/swappiness)"
```

`# name:` and `# about:` are what the app shows. `write` changes a kernel setting and remembers the old value, so that **Undo its changes** can put it back. Plain `echo 40 > /proc/sys/vm/swappiness` works too. The app can undo that only where the script names the whole path.

## When a script runs

- **By hand**, with live output and Stop. It may take ten minutes.
- **With a mode**, after the tweaks of the mode, also when Automatic changes it. It may take one minute, then it is ended.
- **When the phone starts**. If the phone restarts while these scripts run, or within 20 seconds after, they stay off until you turn them on again.

A script with a syntax mistake never starts, not even its first line. Before the first run of a new or changed text, the app shows the commands that can do harm and asks. It looks for words, so it can't see what a script hides. Only run what you trust.

## What a script gets

| Variable | Meaning |
| --- | --- |
| `$MODE` | `battery`, `balanced`, `performance` or `gaming` |
| `$SCRIPT` | the name of the script |
| `$MODDIR` | the folder of the app for the engine |
| `$TWEAKER` | the engine itself, for scripts in other languages: `"$TWEAKER" write FILE VALUE` |

| Helper | What it does |
| --- | --- |
| `write FILE VALUE` | Changes a kernel setting. One that the phone lacks is skipped |
| `write_if FILE VALUE` | The same, for a setting that few phones have: nothing is counted as missing |
| `write_max FILE VALUE` | Never goes below the phone's own value |
| `tune FILE a b c [d]` | One value each for battery, balanced, performance and, if it differs, gaming. `-` leaves it alone. `tune_if` is to `tune` what `write_if` is to `write` |
| `gaming FILE VALUE` | Holds the value in Gaming, and puts the phone's own back in other modes |
| `restore FILE` | Puts the phone's own value back |
| `get FILE`, `own FILE` | Prints the value now, or the phone's own one |
| `has FILE` | Whether the phone has it |
| `list FOLDER [PATTERN]…` | Prints the paths in a folder |
| `setting get\|put\|delete TABLE KEY [VALUE]` | Android's settings. The table is `global`, `secure` or `system` |
| `setting hold TABLE KEY VALUE` | Like `put`, and can be undone |
| `priority PROCESS NUMBER` | From -20, first, to 19, last |
| `run COMMAND…` | Runs an Android tool and logs what it says |
| `later COMMAND…` | Starts one without waiting for it |
| `log TEXT` | A line for the output and the log |

The built-in scripts also use helpers for CPU clusters and the GPU, such as `cpu_limits` and `gpu_limits`. Those scripts show how they are called.

## Programs and other languages

Import a program built for Android's processor, and scripts can call it by its name. It is found before the phone's own tools. The tools of Magisk, KernelSU and APatch, such as `busybox`, are found as well.

A first line such as `#!/system/bin/env python3` runs a script with another interpreter, if the phone has it or you imported it. Such a script has no helpers.

Your own programs, Undo, and scripts that run by themselves need root. With Shizuku a script runs with the rights of ADB, which can't change most kernel settings.

## Editing a tweak of the app

Your text replaces the built-in one the next time a mode is applied, and stays through app updates. It then misses improvements to the original, until you use **Restore the original**.
