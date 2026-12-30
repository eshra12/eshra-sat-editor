#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
REPO_DIR="${1:-/storage/emulated/0/Download/ESHRA_SAT_LICENSE/work594}"
ZIP_FILE="${2:-/storage/emulated/0/Download/ESHRA_SAT_PRO_v6.2.27_APK_BUILD_UPLOAD_READY.zip}"
BRANCH="recovery-main"

if [ ! -d "$REPO_DIR/.git" ]; then
  echo "ERROR: Git repository not found: $REPO_DIR"
  exit 1
fi
if [ ! -f "$ZIP_FILE" ]; then
  echo "ERROR: ZIP file not found: $ZIP_FILE"
  exit 1
fi
cd "$REPO_DIR"
CURRENT_BRANCH=$(git branch --show-current)
if [ "$CURRENT_BRANCH" != "$BRANCH" ]; then
  echo "ERROR: Current branch is $CURRENT_BRANCH, expected $BRANCH. No changes pushed."
  exit 1
fi
unzip -o "$ZIP_FILE" -d .
git status --short
git add -A
if git diff --cached --quiet; then
  echo "No staged changes to commit."
else
  git commit -m "ESHRA SAT PRO v6.2.27 account subscription integration and APK build"
fi
git push origin "$BRANCH"
echo "PUSH COMPLETE. Check GitHub Actions for APK build result; this script does not claim build success."
