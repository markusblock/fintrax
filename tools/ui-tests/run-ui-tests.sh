#!/usr/bin/env bash
set -euo pipefail

mode="${1:-focused}"
shift || true
test_patterns=()
vnc_mode=""

# --- Debug logging with timestamps ---
LOG_FILE="${LOG_FILE:-/workspace/ui/build/test-results/podman-run.log}"
mkdir -p "$(dirname "$LOG_FILE")"
_log() { local msg="[$(date +%T)] [$mode] $*"; echo "$msg"; }
_run_start=$SECONDS
_log "=== UI TEST RUN START (mode=$mode) ==="
_log "Host modules cache: ${GRADLE_RO_DEP_CACHE:-none}"
_log "Build cache: /workspace/.gradle-podman/caches/build-cache-1:rw"
_log "Wrapper dists: /workspace/.gradle-podman/wrapper/dists"

usage() {
    echo "Usage: run-ui-tests [focused|all] [--vnc] | run-ui-tests test <pattern> [<pattern> ...] [--vnc]" >&2
}

case "$mode" in
    focused|all)
        if [[ $# -gt 1 ]] || [[ $# -eq 1 && "$1" != "--vnc" ]]; then
            usage
            exit 2
        fi
        vnc_mode="${1:-}"
        ;;
    test)
        while [[ $# -gt 0 && "$1" != "--vnc" ]]; do
            if [[ -z "$1" ]]; then
                echo "Test patterns must not be empty." >&2
                exit 2
            fi
            test_patterns+=("$1")
            shift
        done
        if [[ ${#test_patterns[@]} -eq 0 ]]; then
            usage
            exit 2
        fi
        if [[ $# -gt 1 ]] || [[ $# -eq 1 && "$1" != "--vnc" ]]; then
            usage
            exit 2
        fi
        vnc_mode="${1:-}"
        ;;
    *)
        echo "Unknown test mode '$mode'.
Try: 'run-ui-tests all' or 'run-ui-tests test org.fintrax.ui.ClassificationsControllerTest'" >&2
        usage >&2
        exit 2
        ;;
esac

if [[ "$mode" == "focused" ]]; then
    : # Run only tests flagged as @FocusedTest
fi

# Build Gradle arg order: global flags -> :ui:test -> test-specific props (--tests MUST come after task)
gradle_global_args=(
    --project-cache-dir "${GRADLE_USER_HOME:-$HOME/.gradle}/project-cache"
    --init-script tools/ui-tests/rerun-tests.gradle
    --no-parallel
    --max-workers=1
    --build-cache
    "--info"
    "--console=plain"
    "-Dorg.gradle.jvmargs=-Xmx384m -Dfile.encoding=UTF-8"
)

gradle_args=( "${gradle_global_args[@]}" :ui:test )
if [[ "$mode" == "focused" ]]; then
    gradle_args+=(-Dfintest.focused=true)
elif [[ "$mode" == "all" ]]; then
    gradle_args+=(-Dfintest.focused=false)
fi
for pattern in "${test_patterns[@]}"; do
    gradle_args+=(--tests "$pattern")
done

xvfb_pid=""
vnc_pid=""
cleanup() {
    if [[ -n "$vnc_pid" ]]; then
        kill "$vnc_pid" 2>/dev/null || true
        wait "$vnc_pid" 2>/dev/null || true
    fi
    if [[ -n "$xvfb_pid" ]]; then
        kill "$xvfb_pid" 2>/dev/null || true
        wait "$xvfb_pid" 2>/dev/null || true
    fi
    rm -f /tmp/fintrax-ui-vnc.pass
}
trap cleanup EXIT

# --- Start Xvfb ---
_xvfb_start=$SECONDS
Xvfb :99 -screen 0 1280x1024x24 -nolisten tcp -ac &
xvfb_pid=$!
export DISPLAY=:99
for _ in {1..50}; do
    if [[ -S /tmp/.X11-unix/X99 ]]; then
        break
    fi
    sleep 0.1
done
_xvfb_elapsed=$((SECONDS - _xvfb_start))
if ! kill -0 "$xvfb_pid" 2>/dev/null || [[ ! -S /tmp/.X11-unix/X99 ]]; then
    _log "ERROR: Xvfb failed to start after ${_xvfb_elapsed}s"
    echo "Could not start the virtual display." >&2
    exit 1
fi
_log "Xvfb ready in ${_xvfb_elapsed}s (DISPLAY=:99)"

# --- VNC (optional) ---
if [[ "$vnc_mode" == "--vnc" ]]; then
    vnc_password="${FINTRAX_UI_VNC_PASSWORD:?VNC password must be supplied by scripts/ui-tests-podman.sh}"
    _vnc_start=$SECONDS
    x11vnc -storepasswd "$vnc_password" /tmp/fintrax-ui-vnc.pass >/dev/null
    x11vnc \
        -display :99 \
        -rfbport 5900 \
        -forever \
        -shared \
        -viewonly \
        -rfbauth /tmp/fintrax-ui-vnc.pass \
        -listen 0.0.0.0 \
        -quiet &
    vnc_pid=$!
    _vnc_elapsed=$((SECONDS - _vnc_start))
    if ! kill -0 "$vnc_pid" 2>/dev/null; then
        _log "ERROR: VNC server crashed after ${_vnc_elapsed}s"
        echo "Could not start the VNC server." >&2
        exit 1
    fi
    _log "View-only VNC password: $vnc_password"
    _log "VNC ready in ${_vnc_elapsed}s on :5900"
else
    _log "VNC mode: disabled (headless)"
fi

# --- Gradle tests ---
_gradle_start=$SECONDS
_log "Starting Gradle tests:"
_log "  Args: ${gradle_args[*]}"
_log "  JVM args: -Xmx384m (MaxRAMPercentage=14, ActiveProcessorCount=2)"

# Run Gradle directly — stdout/stderr goes through podman stream to host terminal.
# The _log() calls above emit phase markers captured by host-side tee.
set +e
./gradlew "${gradle_args[@]}"
gradle_exit=$?

_gradle_elapsed=$((SECONDS - _gradle_start))
if [[ $gradle_exit -eq 0 ]]; then
    _log "BUILD SUCCESSFUL in ${_gradle_elapsed}s"
else
    _log "BUILD FAILED in ${_gradle_elapsed}s (exit code: $gradle_exit)"
fi

_total=$SECONDS
_log "=== RUN COMPLETE in ${_total}s (exit: $gradle_exit) ==="
exit $gradle_exit
