#!/usr/bin/env bash
set -euo pipefail

current_package=${1:?current DMG path required}
previous_package=${2:-}
work_directory=${3:?smoke work directory required}
test_classes=${4:?packaged smoke test classes required}

profile_home=${HOME:?runner profile path required}
smoke_home="$work_directory/home"
isolated="$work_directory/isolated"
mount_point="$work_directory/mount"
installed_app="$work_directory/Applications/Fintrax.app"
profile_fintrax="$profile_home/.fintrax"
profile_demo="$profile_home/.fintrax-demo"
data_sentinel="$profile_fintrax/data/installation-data-sentinel"
backup_sentinel="$profile_fintrax/backups/installation-backup-sentinel"
configuration_sentinel="$profile_fintrax/fintrax.properties"
demo_data_sentinel="$profile_demo/data/installation-data-sentinel"
demo_backup_sentinel="$profile_demo/backups/installation-backup-sentinel"
demo_configuration_sentinel="$profile_demo/fintrax.properties"
smoke_configuration_sentinel="$smoke_home/.fintrax/fintrax.properties"
smoke_data_sentinel="$smoke_home/.fintrax/data/demo-isolation-sentinel"
smoke_backup_sentinel="$smoke_home/.fintrax/backups/demo-isolation-sentinel"
mounted=false

if [[ -e "$profile_fintrax" || -e "$profile_demo" ]]; then
    echo "Refusing to modify existing profile data: $profile_fintrax or $profile_demo" >&2
    exit 1
fi
if [[ -e "$smoke_home" ]]; then
    echo "Refusing to modify existing isolated smoke home: $smoke_home" >&2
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
    rm -f "$demo_data_sentinel" "$demo_backup_sentinel" "$demo_configuration_sentinel"
    rmdir "$profile_demo/data" "$profile_demo/backups" "$profile_demo" 2>/dev/null || true
}
trap cleanup EXIT

mkdir -p "$(dirname "$data_sentinel")" "$(dirname "$backup_sentinel")" \
    "$(dirname "$demo_data_sentinel")" "$(dirname "$demo_backup_sentinel")" \
    "$isolated" "$mount_point" "$(dirname "$installed_app")" \
    "$(dirname "$smoke_data_sentinel")" "$(dirname "$smoke_backup_sentinel")"
printf 'existing data must survive package lifecycle\n' > "$data_sentinel"
printf 'existing backup must survive package lifecycle\n' > "$backup_sentinel"
printf 'smoke.sentinel=existing configuration must survive package lifecycle\n' > "$configuration_sentinel"
printf 'existing demo data must survive package lifecycle\n' > "$demo_data_sentinel"
printf 'existing demo backup must survive package lifecycle\n' > "$demo_backup_sentinel"
printf 'smoke.sentinel=existing demo configuration must survive package lifecycle\n' > "$demo_configuration_sentinel"
printf 'smoke.sentinel=isolated demo launch and reset must preserve personal configuration\n' \
    > "$smoke_configuration_sentinel"
printf 'personal data sentinel\n' > "$smoke_data_sentinel"
printf 'personal backup sentinel\n' > "$smoke_backup_sentinel"

verify_existing_data() {
    grep -Fxq 'existing data must survive package lifecycle' "$data_sentinel"
    grep -Fxq 'existing backup must survive package lifecycle' "$backup_sentinel"
    grep -Fxq 'smoke.sentinel=existing configuration must survive package lifecycle' "$configuration_sentinel"
    [[ $(find "$profile_fintrax" -type f | wc -l | tr -d '[:space:]') == 3 ]]
    grep -Fxq 'existing demo data must survive package lifecycle' "$demo_data_sentinel"
    grep -Fxq 'existing demo backup must survive package lifecycle' "$demo_backup_sentinel"
    grep -Fxq 'smoke.sentinel=existing demo configuration must survive package lifecycle' "$demo_configuration_sentinel"
    [[ $(find "$profile_demo" -type f | wc -l | tr -d '[:space:]') == 3 ]]
}

verify_smoke_personal_data() {
    grep -Fxq 'smoke.sentinel=isolated demo launch and reset must preserve personal configuration' \
        "$smoke_configuration_sentinel"
    grep -Fxq 'personal data sentinel' "$smoke_data_sentinel"
    grep -Fxq 'personal backup sentinel' "$smoke_backup_sentinel"
}

terminate_smoke_processes() {
    local process_ids
    process_ids=$("$JAVA_HOME/bin/jps" -lv 2>/dev/null \
        | awk '$2 == "org.fintrax.app.FintraxApplication" || index($0, "-Dfintrax.demo.smoke=true") > 0 {print $1}' || true)
    if [[ -z "$process_ids" ]]; then
        echo "No packaged Fintrax JVM found; jps output:" >&2
        "$JAVA_HOME/bin/jps" -lv >&2 || true
        return 1
    fi
    echo "Stopping packaged Fintrax JVM(s): $process_ids" >&2
    while read -r process_id; do
        [[ -z "$process_id" ]] || kill -TERM "$process_id" 2>/dev/null || true
    done <<< "$process_ids"
    for _ in {1..10}; do
        process_ids=$("$JAVA_HOME/bin/jps" -lv 2>/dev/null \
            | awk '$2 == "org.fintrax.app.FintraxApplication" || index($0, "-Dfintrax.demo.smoke=true") > 0 {print $1}' || true)
        [[ -n "$process_ids" ]] || return 0
        sleep 1
    done
    process_ids=$("$JAVA_HOME/bin/jps" -lv 2>/dev/null \
        | awk '$2 == "org.fintrax.app.FintraxApplication" || index($0, "-Dfintrax.demo.smoke=true") > 0 {print $1}' || true)
    while read -r process_id; do
        [[ -z "$process_id" ]] || kill -KILL "$process_id" 2>/dev/null || true
    done <<< "$process_ids"
    for _ in {1..5}; do
        process_ids=$("$JAVA_HOME/bin/jps" -lv 2>/dev/null \
            | awk '$2 == "org.fintrax.app.FintraxApplication" || index($0, "-Dfintrax.demo.smoke=true") > 0 {print $1}' || true)
        [[ -n "$process_ids" ]] || return 0
        sleep 1
    done
    echo "Packaged Fintrax JVM did not stop after SIGKILL: $process_ids" >&2
    return 1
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
JAVA_TOOL_OPTIONS="-Duser.home=$smoke_home -Dfintrax.demo.smoke=true" \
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
terminate_smoke_processes
wait "$launcher_pid" 2>/dev/null || true

verify_existing_data
verify_smoke_personal_data

HOME="$smoke_home" JAVA_TOOL_OPTIONS="-Duser.home=$smoke_home -Dfintrax.demo.smoke=true" \
    "$launcher" --demo > "$work_directory/demo-launch.log" 2>&1 &
demo_launcher_pid=$!
sleep 20
if ! kill -0 "$demo_launcher_pid" 2>/dev/null; then
    set +e
    wait "$demo_launcher_pid"
    demo_launch_status=$?
    set -e
    cat "$work_directory/demo-launch.log" >&2
    echo "Fintrax DMG demo exited during smoke launch (exit $demo_launch_status)" >&2
    exit 1
fi
terminate_smoke_processes
wait "$demo_launcher_pid" 2>/dev/null || true
verify_smoke_personal_data
if [[ ! -s "$smoke_home/.fintrax-demo/fintrax.properties" ]] \
    || [[ ! -d "$smoke_home/.fintrax-demo/data" ]] \
    || [[ ! -d "$smoke_home/.fintrax-demo/backups" ]] \
    || ! find "$smoke_home/.fintrax-demo/data" -type f -print -quit | grep -q .; then
    cat "$work_directory/demo-launch.log" >&2
    echo "Fintrax DMG did not create a seeded isolated demo profile" >&2
    exit 1
fi

app_lib="$installed_app/Contents/app"
runtime_java="$JAVA_HOME/bin/java"
if [[ ! -x "$runtime_java" || ! -d "$app_lib" \
    || ! -f "$test_classes/org/fintrax/app/PackagedDemoResetSmoke.class" ]]; then
    echo "Packaged demo reset smoke prerequisites missing: java=$runtime_java app=$app_lib tests=$test_classes" >&2
    exit 1
fi
if ! env -u FINTRAX_CONFIG_PATH -u FINTRAX_STORAGE_PATH -u FINTRAX_BACKUP_PATH \
    -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS \
    HOME="$smoke_home" "$runtime_java" "-Duser.home=$smoke_home" \
    -cp "$app_lib/*:$test_classes" org.fintrax.app.PackagedDemoResetSmoke \
    > "$work_directory/demo-reset.log" 2>&1; then
    cat "$work_directory/demo-reset.log" >&2
    echo "Packaged demo reset/reseed smoke check failed" >&2
    exit 1
fi
verify_smoke_personal_data

rm -rf "$installed_app"
verify_existing_data
verify_smoke_personal_data
echo "macOS DMG install/replace/launch/remove smoke check passed"
