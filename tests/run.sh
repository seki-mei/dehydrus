#!/bin/sh
# Run build.sh first. Works in a temporary folder.
set -e
export LC_ALL=C.UTF-8
here=$(cd "$(dirname "$0")" && pwd); export PAGE="$here/../assets/index.html"
cp -r "$here/../build/classes" "${tmp:=$(mktemp -d)}/classes"; trap 'rm -rf "$tmp"' EXIT; cd "$tmp"
python3 "$here/gen.py"
javac -cp classes -d classes "$here"/*.java
java -cp classes ScannerCheck
java -cp classes ThumbsCheck
java -cp classes OffersCheck
python3 "$here/ui.py"
python3 "$here/ui_gestures.py"
python3 "$here/ui_select.py"
