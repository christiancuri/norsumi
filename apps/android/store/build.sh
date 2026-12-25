#!/usr/bin/env bash
# Makes every picture of the Google Play listing again, from the app's own screens, and checks the length of the texts.
# It needs the Android SDK, like any build, and no phone or emulator. The texts (*.txt) are written by hand.
set -euo pipefail
cd "$(dirname "$0")"

cp ../../../brand/android/playstore-512.png icon.png
(cd .. && ./gradlew :app:testDebugUnitTest -PstoreGraphics --tests '*StoreGraphicsTest')

check() { # file, limit of Google Play
    local text length
    text="$(cat "$1")" # without the last line break
    length="$(printf %s "$text" | LC_ALL=en_US.UTF-8 wc -m | tr -d ' ')"
    echo "$1: $length of $2 characters"
    [ "$length" -le "$2" ]
}
for language in en-US pt-BR; do
    check "$language/title.txt" 30
    check "$language/short_description.txt" 80
    check "$language/full_description.txt" 4000
done
