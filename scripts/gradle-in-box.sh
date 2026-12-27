#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

exec env -u 'BASH_FUNC_clearLmod%%' distrobox enter homeostasis-box -- \
    bash --noprofile --norc -c '
        set -euo pipefail
        export JAVA_HOME="$HOME/.local/share/jdk/jdk-17.0.21.1+2"
        export PATH="$JAVA_HOME/bin:$PATH"
        export ANDROID_HOME="$HOME/Android/Sdk"
        cd "$1"
        shift
        exec ./gradlew "$@"
    ' bash "$root" "$@"
