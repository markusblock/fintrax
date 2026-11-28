#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# --- Argument parsing: flags anywhere, collect non-flag args ---
headless_mode=false
non_flag_args=()
for arg in "$@"; do
    case "$arg" in
        --headless) headless_mode=true ;;
        *) non_flag_args+=("$arg") ;;
    esac
done
mode="${non_flag_args[0]:-focused}"
original_args=("$@")
mode_args=("${non_flag_args[@]:1}")
screen_sharing_pid=""

usage() {
    cat <<EOF
Usage: $0 [focused|all]
       $0 test <Gradle --tests pattern> [<pattern> ...]
       $0 --headless [focused|all|test]

Flags:
  --headless   Skip VNC setup and Screen Sharing (faster startup)

Examples:
  $0 test org.fintrax.ui.RulesControllerTest
  $0 test 'org.fintrax.ui.RulesControllerTest.editingRule*'
  $0 --headless all
  $0 --headless test 'org.fintrax.ui.*ControllerTest'
EOF
}

close_screen_sharing() {
    if [[ -n "$screen_sharing_pid" ]] && kill -0 "$screen_sharing_pid" 2>/dev/null; then
        kill -TERM "$screen_sharing_pid" 2>/dev/null || true
    fi
}
trap close_screen_sharing EXIT

open_screen_sharing() {
    local previous_pid current_pid
    previous_pid="$(pgrep -nx "Screen Sharing" 2>/dev/null || true)"
    if ! open -n -a "Screen Sharing" "vnc://vnc:${vnc_password}@localhost:${vnc_port}"; then
        echo "Screen Sharing did not open; connect manually to localhost:${vnc_port}." >&2
        return
    fi

    for _ in {1..50}; do
        current_pid="$(pgrep -nx "Screen Sharing" 2>/dev/null || true)"
        if [[ -n "$current_pid" && "$current_pid" != "$previous_pid" ]]; then
            screen_sharing_pid="$current_pid"
            return
        fi
        sleep 0.1
    done

    echo "Could not isolate the test's Screen Sharing instance." >&2
}

if [[ "$mode" == "--help" || "$mode" == "-h" ]]; then
    usage
    exit 0
fi

if [[ $# -gt 0 ]]; then shift; fi
case "$mode" in
    focused|all)
        [[ $# -gt 0 ]] && { usage >&2; exit 2; }
        ;;
    test)
        [[ $# -eq 0 ]] && { usage >&2; exit 2; }
        mode_args=("$@")
        for pattern in "${mode_args[@]}"; do
            [[ -z "$pattern" ]] && { echo "Test patterns must not be empty." >&2; exit 2; }
        done
        ;;
    *)
        echo "Unknown test mode '$mode'." >&2
        usage >&2
        exit 2
        ;;
esac

if ! command -v podman >/dev/null 2>&1; then
    echo "Podman is required. Install Podman and retry." >&2
    exit 1
fi

if ! command -v openssl >/dev/null 2>&1; then
    echo "OpenSSL is required to generate an ephemeral VNC password." >&2
    exit 1
fi

if ! podman info >/dev/null 2>&1; then
    echo "Podman is not running. On macOS, start its VM with 'podman machine start'." >&2
    exit 1
fi

vnc_port_setting="${FINTRAX_UI_VNC_PORT:-5900}"
use_random_vnc_port=false
container_name=""
if [[ "$vnc_port_setting" == "random" ]]; then
    use_random_vnc_port=true
    container_name="fintrax-ui-tests-$$"
else
    if [[ ! "$vnc_port_setting" =~ ^[0-9]+$ ]]; then
        echo "FINTRAX_UI_VNC_PORT must be 'random' or a port number between 1 and 65535." >&2
        exit 2
    fi
    vnc_port_number=$((10#$vnc_port_setting))
    if ((vnc_port_number < 1 || vnc_port_number > 65535)); then
        echo "FINTRAX_UI_VNC_PORT must be 'random' or a port number between 1 and 65535." >&2
        exit 2
    fi
    vnc_port="$vnc_port_number"
fi

if [[ "${FINTRAX_UI_TEST_LOCK_OWNER_PID:-}" != "$$" ]]; then
    lock_file="$HOME/.cache/fintrax/ui-tests-podman.lock"
    exec bash "$repo_root/scripts/ui-tests-lock.sh" "$lock_file" \
        "$repo_root/scripts/ui-tests-podman.sh" "${original_args[@]}"
fi

vnc_password="$(openssl rand -hex 4)"

podman_args=(
    --platform linux/amd64
    --rm
    --userns=keep-id
    --volume "$repo_root:/workspace:rw"
    --workdir /workspace
    --env GRADLE_USER_HOME=/workspace/.gradle-podman
    --env FINTRAX_UI_TEST_FAILURE_SCREENSHOT_DIR=/workspace/ui/build/test-failures
    --env "JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=14 -XX:ActiveProcessorCount=2"
    --env LOG_FILE=/workspace/ui/build/test-results/podman-run.log
    --env "FINTRAX_UI_VNC_PASSWORD=$vnc_password"
)
host_gradle_ro_cache="$HOME/.gradle/caches/modules-2"
if [[ -d "$host_gradle_ro_cache" ]]; then
    podman_args+=(
        --volume "$host_gradle_ro_cache:/gradle-ro/modules-2:ro"
        --env GRADLE_RO_DEP_CACHE=/gradle-ro
    )
fi

seed_dir="$repo_root/.gradle-podman-seed"
mkdir -p "$seed_dir"
host_dists="$HOME/.gradle/wrapper/dists"
if [[ -d "$host_dists" && -n "$(ls -A "$host_dists" 2>/dev/null)" ]]; then
    rsync -a --ignore-existing "$host_dists/" "$seed_dir/" 2>/dev/null || true
fi
podman_args+=(--volume "$seed_dir:/workspace/.gradle-podman/wrapper/dists:rw")

buildcache_dir="$repo_root/.gradle-podman-buildcache"
mkdir -p "$buildcache_dir"
podman_args+=(--volume "$buildcache_dir:/workspace/.gradle-podman/caches/build-cache-1:rw")

if [[ "$use_random_vnc_port" == true ]]; then
    podman_args+=(--name "$container_name" --publish "127.0.0.1::5900")
else
    podman_args+=(--publish "127.0.0.1:${vnc_port}:5900")
fi

image="fintrax-ui-tests:local"

# --- Environment diagnostics ---
log_path="$repo_root/ui/build/test-results/podman-run.log"
_image_before=$(podman inspect "$image" 2>/dev/null | grep '"Created"' || echo "")
_podman_version=$(podman version --format '{{.Client.Version}}' 2>/dev/null || echo "unknown")
_seed_size=$(du -sk "$seed_dir" 2>/dev/null | awk '{print $1}')
_buildcache_size=$(du -sk "$buildcache_dir" 2>/dev/null | awk '{print $1}')
_ro_size=$( [[ -d "$host_gradle_ro_cache" ]] && du -sk "$host_gradle_ro_cache" 2>/dev/null | awk '{print $1}' || echo 0 )

echo "Diagnostics:"
echo "  Podman version: $_podman_version"
echo "  Host modules cache: ${_ro_size:-0}KB mounted"
echo "  Wrapper dists seeded: ${_seed_size:-0}KB"
echo "  Build cache: ${_buildcache_size:-0}KB"
echo ""
echo "Log file: $log_path"

_build_start=$SECONDS
podman build \
    --platform linux/amd64 \
    --file "$repo_root/tools/ui-tests/Containerfile" \
    --tag "$image" \
    "$repo_root/tools/ui-tests"
_build_elapsed=$((SECONDS - _build_start))
_image_after=$(podman inspect "$image" 2>/dev/null | grep '"Created"' || echo "")
if [[ "$_image_before" == "$_image_after" && -n "$_image_before" ]]; then
    echo "Image: all layers cached (${_build_elapsed}s)"
else
    echo "Image: rebuilt or first run (${_build_elapsed}s)"
fi
echo ""

# Compute image detail string for log file
if [[ "$_image_before" == "$_image_after" && -n "$_image_before" ]]; then
    _img_detail="all layers cached (${_build_elapsed}s)"
else
    _img_detail="rebuilt or first run (${_build_elapsed}s)"
fi

test_runner_args=(/usr/local/bin/run-ui-tests "$mode")
if [[ ${#mode_args[@]} -gt 0 ]]; then
    test_runner_args+=("${mode_args[@]}")
fi
if [[ "$headless_mode" == false ]]; then
    test_runner_args+=(--vnc)
fi

_run_start=$SECONDS

# Headless: foreground run. Stdout/stderr captured by host-side tee into
# log file AND terminal — ONE tee fork, NOT per-line.
if [[ "$headless_mode" == true ]]; then
    mkdir -p "$(dirname "$log_path")"
    # Write host diagnostic headers to log file
    {
        echo "[$(date +%T)] [host] === UI TEST RUN START (headless) ==="
        echo "[$(date +%T)] [host] Podman version: $_podman_version"
        echo "[$(date +%T)] [host] Image: $_img_detail"
        echo "[$(date +%T)] [host] Host modules cache: ${_ro_size:-0}KB mounted"
        echo "[$(date +%T)] [host] Wrapper dists seeded: ${_seed_size:-0}KB"
        echo "[$(date +%T)] [host] Build cache: ${_buildcache_size:-0}KB"
    } > "$log_path"
    set +e
    # Capture ALL container output via single tee into log file AND terminal
    podman run "${podman_args[@]}" "$image" "${test_runner_args[@]}" \
        | tee -a "$log_path"
    _pipe_exit=${PIPESTATUS[0]:-$?}
    test_status=$_pipe_exit
else
    # VNC: need background container for port polling.
    podman run "${podman_args[@]}" "$image" "${test_runner_args[@]}" &
    container_pid=$!

    if [[ "$use_random_vnc_port" == true ]]; then
        for _ in {1..50}; do
            if ! kill -0 "$container_pid" 2>/dev/null; then break; fi
            port_mapping="$(podman port "$container_name" 5900/tcp 2>/dev/null || true)"
            candidate_port="${port_mapping##*:}"
            if [[ "$candidate_port" =~ ^[0-9]+$ ]]; then
                candidate_port_number=$((10#$candidate_port))
                if ((candidate_port_number >= 1 && candidate_port_number <= 65535)); then
                    vnc_port="$candidate_port_number"
                    break
                fi
            fi
            sleep 0.2
        done
    fi

    if [[ -n "$vnc_port" ]]; then
        echo "VNC host port: ${vnc_port}"
    fi

    vnc_ready=false
    if [[ -n "$vnc_port" ]] && command -v nc >/dev/null 2>&1; then
        for _ in {1..50}; do
            if ! kill -0 "$container_pid" 2>/dev/null; then break; fi
            if nc -z -w 1 127.0.0.1 "$vnc_port" >/dev/null 2>&1; then
                vnc_ready=true
                break
            fi
            sleep 0.2
        done
    fi

    if [[ "$vnc_ready" == true ]]; then
        sleep 2
        if [[ "$(uname -s)" == "Darwin" ]]; then
            echo "Opening VNC at vnc://localhost:${vnc_port}"
            open_screen_sharing
        fi
    else
        if [[ -n "$vnc_port" ]]; then
            echo "VNC did not become ready on localhost:${vnc_port}; UI tests are still running." >&2
        else
            echo "Could not determine the random VNC port; UI tests are still running." >&2
        fi
    fi

    set +e
    wait "$container_pid"
    test_status=$?
    set -e
fi

_run_elapsed=$((SECONDS - _run_start))
_mn=$(( _run_elapsed / 60 ))
_sc=$(( _run_elapsed % 60 ))
echo ""
printf "═══════════════════════════════════════\n"
echo "[HOST] TOTAL WALL TIME: ${_mn}m${_sc}s"
echo "[HOST] Exit code: $test_status"
echo "[HOST] Log file: $log_path"
echo "═══════════════════════════════════════"
exit "$test_status"
