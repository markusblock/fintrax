#!/usr/bin/env bash
set -euo pipefail

current_package=${1:?current DMG path required}
previous_package=${2:-}
work_directory=${3:?smoke work directory required}

profile_home=${HOME:?runner profile path required}
smoke_home="$work_directory/home"
isolated="$work_directory/isolated"
mount_point="$work_directory/mount"
installed_app="$work_directory/Applications/Fintrax.app"
profile_fintrax="$profile_home/.fintrax"
data_sentinel="$profile_fintrax/data/installation-data-sentinel"
backup_sentinel="$profile_fintrax/backups/installation-backup-sentinel"
configuration_sentinel="$profile_fintrax/fintrax.properties"
mounted=false

if [[ -e "$profile_fintrax" ]]; then
    echo "Refusing to modify existing profile data: $profile_fintrax" >&2
    exit 1
fi

detach_dmg() {
    if [[ "$mounted" == true ]]; then
        hdiutil detach -quiet "$mount_point"
        mounted=false
    fi
}

cleanup() {
    detach_dmg || true
    rm -f "$data_sentinel" "$backup_sentinel" "$configuration_sentinel"
    rmdir "$profile_fintrax/data" "$profile_fintrax/backups" "$profile_fintrax" 2>/dev/null || true
}
trap cleanup EXIT

mkdir -p "$(dirname "$data_sentinel")" "$(dirname "$backup_sentinel")" \
    "$isolated" "$mount_point" "$(dirname "$installed_app")" "$smoke_home"
printf 'existing data must survive package lifecycle\n' > "$data_sentinel"
printf 'existing backup must survive package lifecycle\n' > "$backup_sentinel"
printf 'smoke.sentinel=existing configuration must survive package lifecycle\n' > "$configuration_sentinel"

verify_existing_data() {
    grep -Fxq 'existing data must survive package lifecycle' "$data_sentinel"
    grep -Fxq 'existing backup must survive package lifecycle' "$backup_sentinel"
    grep -Fxq 'smoke.sentinel=existing configuration must survive package lifecycle' "$configuration_sentinel"
    [[ $(find "$profile_fintrax" -type f | wc -l | tr -d '[:space:]') == 3 ]]
}

install_dmg_app() {
    local package=$1
    hdiutil attach -quiet -readonly -nobrowse -mountpoint "$mount_point" "$package"
    mounted=true
    ditto "$mount_point/Fintrax.app" "$installed_app"
    detach_dmg
}

if [[ -n "$previous_package" ]]; then
    install_dmg_app "$previous_package"
    verify_existing_data
    rm -rf "$installed_app"
fi

install_dmg_app "$current_package"
verify_existing_data

launcher="$installed_app/Contents/MacOS/Fintrax"
test -x "$launcher"
log_file="$work_directory/launch.log"
HOME="$smoke_home" \
JAVA_TOOL_OPTIONS="-Duser.home=$smoke_home" \
    "$launcher" \
    "--fintrax.storage.path=$isolated/data" \
    "--fintrax.backup.path=$isolated/backups" \
    "--fintrax.config.path=$isolated/fintrax.properties" \
    > "$log_file" 2>&1 &
launcher_pid=$!
sleep 20
if ! kill -0 "$launcher_pid" 2>/dev/null; then
    set +e
    wait "$launcher_pid"
    launch_status=$?
    set -e
    cat "$log_file" >&2
    echo "Fintrax DMG app exited during smoke launch (exit $launch_status)" >&2
    exit 1
fi
kill "$launcher_pid"
wait "$launcher_pid" 2>/dev/null || true

verify_existing_data
rm -rf "$installed_app"
verify_existing_data
echo "macOS DMG install/replace/launch/remove smoke check passed"
