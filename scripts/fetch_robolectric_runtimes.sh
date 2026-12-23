#!/usr/bin/env bash
# Puts the Android runtimes the unit tests use into ~/.m2, where Robolectric looks first.
# Robolectric gives up at the first HTTP error from Maven Central; this retries (e.g. on 429).
# Update the list when Robolectric, targetSdk or a test's @Config(sdk = ...) changes; a
# runtime missing here is still downloaded by Robolectric itself.
set -euo pipefail

RUNTIMES=(
  9-robolectric-4913185-2-i7 # SDK 28
  10-robolectric-5803371-i7  # SDK 29
  12-robolectric-7732740-i7  # SDK 31
  13-robolectric-9030017-i7  # SDK 33
  16-robolectric-13921718-i7 # SDK 36
)
ARTIFACT=org/robolectric/android-all-instrumented
REPO_URL=https://repo.maven.apache.org/maven2
LOCAL_REPO=${1:-$HOME/.m2/repository}

fetch() {
  curl -fsSL --retry 8 --retry-all-errors --retry-max-time 300 -o "$2" "$1"
}

for version in "${RUNTIMES[@]}"; do
  jar=android-all-instrumented-$version.jar
  dir=$LOCAL_REPO/$ARTIFACT/$version
  if [ -f "$dir/$jar" ]; then
    echo "$jar: cached"
    continue
  fi
  mkdir -p "$dir"
  fetch "$REPO_URL/$ARTIFACT/$version/$jar.sha512" "$dir/$jar.sha512"
  fetch "$REPO_URL/$ARTIFACT/$version/$jar" "$dir/$jar.part"
  echo "$(cut -c1-128 "$dir/$jar.sha512")  $dir/$jar.part" | sha512sum --check --quiet
  mv "$dir/$jar.part" "$dir/$jar"
  echo "$jar: downloaded"
done
