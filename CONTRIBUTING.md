# Contributing

Thank you for helping improve SAT Studio.

## Bug reports

Open a GitHub Issue and include:
- App version and Android version.
- The file type involved (DB15/BIN/ABS, M3U, or M3U8).
- Exact steps to reproduce the issue and expected versus actual behavior.
- A sanitized log or screenshot when useful.

Do not upload private channel databases, credentials, signing files, or personal information.

## Code changes

- Keep changes focused and explain the user-visible effect.
- Preserve the existing package ID unless a migration is explicitly intended.
- Do not change M3U/M3U8 behavior as collateral work for Sunplus changes, or vice versa.
- Do not claim DB15S write support unless it has been implemented and tested.
- Do not commit keystores, passwords, tokens, generated APKs, or local machine configuration.
- Run the relevant build and tests available for the change; report checks that could not be run.

## Pull requests

Describe the problem, implementation, test evidence, and any compatibility risks. Include before/after screenshots for UI changes where practical.
