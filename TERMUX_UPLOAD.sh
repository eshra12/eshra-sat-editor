#!/data/data/com.termux/files/usr/bin/bash
set -e
REPO_DIR="${1:-$HOME/Sunpuls-}"
ZIP_FILE="${2:-$HOME/storage/downloads/ESHRA_SAT_v6.2.0_MULTI_ENGINE.zip}"

cd "$REPO_DIR"
unzip -o "$ZIP_FILE" -d .
git status
git add .
git commit -m "v6.2.0: Modular engines (DB15, M3U/M3U8, Camex RO) + unified UI"
git push origin main
