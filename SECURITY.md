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

## Scope notes

- AndroidTweaker runs privileged shell commands only through root or Shizuku sessions that you grant. Reports of the app running such a command without your action are in scope.
- The update path (GitHub API → download → SHA-256 → same-signer check → system installer) is in scope.
- The development signing key in `app/release.keystore` is public by design so contributors can build compatible releases. Forks that publish to users should use their own private key.
