#!/bin/bash
# Called after clean package. Keep Docker tags tied to the JAR we actually built.
set -eu
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../target"
shopt -s nullglob
jars=(maven-tools-mcp-*.jar)
if [[ ${#jars[@]} != 1 || ! ${jars[0]} =~ ^maven-tools-mcp-([0-9]+\.[0-9]+\.[0-9]+(-SNAPSHOT)?)\.jar$ ]]; then
    echo "Expected one versioned Maven Tools JAR in target. Run ./mvnw clean package." >&2
    exit 1
fi
printf '%s\n' "${BASH_REMATCH[1]}"
