#!/usr/bin/env bash
# sudo apt install libandroid-json-org-java
set -euo pipefail
cd "$(dirname "$0")/.."
J=/usr/share/java/json-android.jar; O=$(mktemp -d)
javac -nowarn -encoding UTF-8 -cp "$J" -d "$O" relais/src/com/haseosama/strates/relais/Meta.java tests/com/haseosama/strates/relais/MetaTest.java
java -Dhttp.nonProxyHosts=127.0.0.1 -cp "$J:$O" com.haseosama.strates.relais.MetaTest
