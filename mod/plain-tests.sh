#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
between=:
[[ ${RUNNER_OS:-} == Windows ]] && between=';'
mkdir -p "temp with spaces"
java -Djava.awt.headless=true "-Djava.io.tmpdir=temp with spaces" -Dframes=protocol/v3/frames.json -Dbranding=branding.toml \
    -cp "classes${between}libs/*" org.junit.platform.console.ConsoleLauncher execute --scan-classpath classes --details=tree --disable-banner \
    --include-classname 'odyssey\.(FoldersTest|LookupTest|MapTest|SaverTest|SettingsTest|(chat|map|net)\..*Test)' --reports-dir reports --fail-if-no-tests
