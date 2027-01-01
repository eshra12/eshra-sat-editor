# Security policy

## Reporting a vulnerability

Please do not disclose exploitable security details in a public issue. Use GitHub's private vulnerability reporting for this repository when available. If it is unavailable, contact the repository maintainer privately through a verified channel listed on the repository profile.

Include the affected version, impact, reproduction steps, and a proposed mitigation if known. Do not include real user data or private receiver files.

## Sensitive project material

Never commit:
- Android keystores or signing configuration containing passwords.
- GitHub tokens, service-role keys, API credentials, or private keys.
- User-specific receiver databases, playlists, or diagnostic logs containing personal data.

If a secret is exposed, revoke or rotate it immediately; deleting it from the latest commit is not sufficient because Git history may retain it.
