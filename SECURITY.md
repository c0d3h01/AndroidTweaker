# Security policy

## Supported versions

Only the latest stable release receives fixes. Installed apps update from Settings → Updates.

| Version | Supported |
| --- | --- |
| 3.x (latest) | ✓ |
| 2.x and earlier, Magisk-module builds | ✗ |

## Reporting a vulnerability

Please **do not** open a public issue for security problems. Use GitHub's [private vulnerability reporting](https://github.com/c0d3h01/AndroidTweaker/security/advisories/new) and include:

- the affected version and device (Settings → Diagnostics → Share contains both);
- steps to reproduce, and the impact you observed;
- whether root or Shizuku was connected.

You'll get an acknowledgement within 7 days. Fixes are released as a new stable version and credited in the changelog unless you prefer otherwise.

## How updates are verified

An update has to pass every check before Android's installer sees it. A download that fails one is deleted.

```mermaid
flowchart TD
    check["Check GitHub Releases<br/>daily or on request"] --> newer("Newer stable release?")
    newer -->|no| done["Up to date"]
    newer -->|yes| ask["Offer it; the user taps Update"]
    ask --> download["Download the APK"]
    download --> sha("SHA-256 matches?")
    sha -->|"no, or unavailable"| reject["Delete and report"]
    sha -->|yes| package("Same app, and the<br/>expected newer build?")
    package -->|no| reject
    package -->|yes| signer("Same signer as<br/>the installed copy?")
    signer -->|no| reject
    signer -->|yes| install["Android's installer asks the user"]
```

## Scope notes

- AndroidTweaker runs privileged shell commands only through root or Shizuku sessions that you grant. Reports of the app running such a command without your action are in scope.
- The update path [shown above](#how-updates-are-verified) is in scope.
- Signing keys belong in the ignored `signing/` folder and never in the repository. The key that signs releases up to 3.6.0 was committed as `app/release.keystore` and is still in the history, so treat it as public. Later releases use a private key. Android 9 and newer trust only that key once such a release is installed; Android 8 can't change keys and keeps trusting the old one. Forks that publish to users should use their own private key.
