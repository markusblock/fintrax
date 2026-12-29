#!/usr/bin/env bash
set -euo pipefail

current_package=${1:?current AppImage path required}
previous_package=${2:-}
work_directory=${3:?smoke work directory required}

profile_home=${HOME:?runner profile path required}
smoke_home="$work_directory/home"
isolated="$work_directory/isolated"
installed_package="$work_directory/Fintrax.AppImage"
profile_fintrax="$profile_home/.fintrax"
profile_demo="$profile_home/.fintrax-demo"
data_sentinel="$profile_fintrax/data/installation-data-sentinel"
backup_sentinel="$profile_fintrax/backups/installation-backup-sentinel"
configuration_sentinel="$profile_fintrax/fintrax.properties"
demo_data_sentinel="$profile_demo/data/installation-data-sentinel"
demo_backup_sentinel="$profile_demo/backups/installation-backup-sentinel"
demo_configuration_sentinel="$profile_demo/fintrax.properties"

if [[ -e "$profile_fintrax" || -e "$profile_demo" ]]; then
    echo "Refusing to modify existing profile data: $profile_fintrax or $profile_demo" >&2
    exit 1
fi

cleanup_profile() {
    rm -f "$data_sentinel" "$backup_sentinel" "$configuration_sentinel"
    rmdir "$profile_fintrax/data" "$profile_fintrax/backups" "$profile_fintrax" 2>/dev/null || true
    rm -f "$demo_data_sentinel" "$demo_backup_sentinel" "$demo_configuration_sentinel"
    rmdir "$profile_demo/data" "$profile_demo/backups" "$profile_demo" 2>/dev/null || true
}
trap cleanup_profile EXIT

mkdir -p "$(dirname "$data_sentinel")" "$(dirname "$backup_sentinel")" \
    "$(dirname "$demo_data_sentinel")" "$(dirname "$demo_backup_sentinel")" "$isolated" "$smoke_home"
mkdir -p "$smoke_home/.fintrax"
touch "$smoke_home/.fintrax/fintrax.properties"
printf 'existing data must survive package lifecycle\n' > "$data_sentinel"
printf 'existing backup must survive package lifecycle\n' > "$backup_sentinel"
printf 'smoke.sentinel=existing configuration must survive package lifecycle\n' > "$configuration_sentinel"
printf 'existing demo data must survive package lifecycle\n' > "$demo_data_sentinel"
printf 'existing demo backup must survive package lifecycle\n' > "$demo_backup_sentinel"
printf 'smoke.sentinel=existing demo configuration must survive package lifecycle\n' > "$demo_configuration_sentinel"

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

if [[ -n "$previous_package" ]]; then
    cp "$previous_package" "$installed_package"
    chmod +x "$installed_package"
    verify_existing_data
fi

cp "$current_package" "$installed_package"
chmod +x "$installed_package"
verify_existing_data

log_file="$work_directory/launch.log"
set +e
HOME="$smoke_home" \
JAVA_TOOL_OPTIONS="-Duser.home=$smoke_home" \
APPIMAGE_EXTRACT_AND_RUN=1 \
timeout --kill-after=5s 30s xvfb-run --auto-servernum "$installed_package" \
    "--fintrax.storage.path=$isolated/data" \
    "--fintrax.backup.path=$isolated/backups" \
    "--fintrax.config.path=$isolated/fintrax.properties" \
    > "$log_file" 2>&1
launch_status=$?
set -e

if [[ $launch_status -ne 124 ]]; then
    cat "$log_file" >&2
    echo "Fintrax AppImage did not remain running during smoke launch (exit $launch_status)" >&2
    exit 1
fi

verify_existing_data
rm "$installed_package"
verify_existing_data
echo "Linux x64 AppImage install/replace/launch/remove smoke check passed"
