#!/bin/sh
set -eu
cd "$(dirname "$0")"
version=$(sed -n 's|.*"refs/tags/\(v[0-9.]*\)".*|\1|p' package.lock | sort -u)
case $version in v[0-9]*[0-9]) ;; *) echo "package.lock names no Blood version" >&2; exit 1 ;; esac
[ "$(printf '%s\n' "$version" | wc -l)" -eq 1 ] || { echo "package.lock names several Blood versions" >&2; exit 1; }
release="https://github.com/anomalyco/blood/releases/download/$version"
file="blood-${version#v}-linux-x86_64.tar.gz"
mkdir -p "$1"
cd "$1"
curl --fail --silent --show-error --location --retry 3 --remote-name "$release/$file" --remote-name "$release/SHA256SUMS.txt"
grep -F "  $file" SHA256SUMS.txt | sha256sum --check
tar -xzf "$file"
rm "$file" SHA256SUMS.txt
