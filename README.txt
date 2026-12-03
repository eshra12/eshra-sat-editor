ESHRA SAT Editor - Android starter project

This is a read-only Android prototype. It opens a .bin file using Android's document picker and displays its signature, selected little-endian header values, and printable ASCII strings.

It does NOT yet decode channel/transponder records and does NOT write/export files. Do not use it to modify receiver databases.

Build APK without a computer (GitHub Actions):
1. Create a new empty GitHub repository, for example: eshra-sat-editor.
2. Upload the CONTENTS of this folder to the repository's main branch (the .github folder must also be uploaded).
3. Open the repository's Actions tab and select "Build Android APK".
4. Press "Run workflow" and confirm.
5. When the run finishes successfully, open the run and download the artifact named "ESHRA-SAT-Editor-debug-apk".
6. Extract the downloaded artifact ZIP; install app-debug.apk on Android. Android may ask permission to install from that browser/file manager.

The workflow also runs automatically whenever you push a commit to main.

Target first format: the supplied db15S sample for Sunplus 1506HV. File parsing must be validated against receiver behavior before enabling write/export.
