#!/usr/bin/env bash
# Runs on dev, started by push.sh. Applies what changed since the last push to the server in $BASE/data,
# then does the least it can: nothing, /reload over RCON, a restart, or an image rebuild.
#
# It compares the new snapshot ($BASE/incoming) with the last one pushed ($BASE/last), not with the live server,
# because the server rewrites many config files on start and those rewrites are not your changes.
set -euo pipefail

BASE="${MONI_DEV_DIR:-$HOME/monifactory-dev}"
IN="$BASE/incoming"
LAST="$BASE/last"
DATA="$BASE/data"
MODS_IN="$BASE/mods-incoming"

mode=""
forced=""
wait_ready=1
with_mods=0
while [ $# -gt 0 ]; do
    case "$1" in
        --mode) mode="$2"; shift 2 ;;
        --restart) forced=restart; shift ;;
        --reload) forced=reload; shift ;;
        --no-wait) wait_ready=0; shift ;;
        --mods) with_mods=1; shift ;;
        *) echo "remote-apply: unknown option $1" >&2; exit 2 ;;
    esac
done

cd "$BASE"
mkdir -p "$LAST" "$DATA"
compose() { docker compose --project-directory "$BASE" -f "$BASE/compose.yaml" "$@"; }

# Pack mode: normal, hard or expert. The overrides folder for hard is called hardmode.
mode_file="$BASE/packmode"
old_mode="$(cat "$mode_file" 2>/dev/null || echo normal)"
[ -n "$mode" ] || mode="$old_mode"
case "$mode" in
    normal) mode_dir=normal ;;
    hard) mode_dir=hardmode ;;
    expert) mode_dir=expert ;;
    *) echo "remote-apply: pack mode must be normal, hard or expert, not '$mode'" >&2; exit 2 ;;
esac

need=none   # none < reload < restart < rebuild
# The action still owed is kept in $BASE/pending until it has run, so a push that fails or is interrupted
# after applying files (or mods, or a mode switch) still gets its reload or restart on the next try.
pending_file="$BASE/pending"
rank() { case "$1" in none) echo 0 ;; reload) echo 1 ;; restart) echo 2 ;; rebuild) echo 3 ;; *) echo "remote-apply: bad action '$1'" >&2; exit 2 ;; esac; }
raise() {
    if [ "$(rank "$1")" -gt "$(rank "$need")" ]; then
        need="$1"
        echo "$need" > "$pending_file"
    fi
}
if [ -f "$pending_file" ]; then
    owed="$(cat "$pending_file")"
    echo "  owed from an earlier push that did not finish: $owed"
    raise "$owed"
fi
touch_config=0
default_configs=0
notes=()
changed=0

if [ -d "$IN" ]; then
    # Itemized dry run: ">f..." is a new or changed file, "*deleting" a removed one.
    while IFS= read -r line; do
        flags="${line:0:11}"
        path="${line:12}"
        case "$flags" in
            '*deleting'*) action=delete ;;
            '>f'*) action=copy ;;
            *) continue ;;
        esac
        [ "${path: -1}" = "/" ] && continue
        changed=$((changed + 1))
        if [ "$changed" -le 20 ]; then echo "  ${action/copy/changed}: $path"; fi

        # Record what the change needs before applying it.
        case "$path" in
            kubejs/server_scripts/* | kubejs/data/*) raise reload ;;
            kubejs/startup_scripts/* | kubejs/config/*) raise restart ;;
            config/* | config-overrides/*) raise restart; touch_config=1 ;;
            defaultconfigs/*) default_configs=1 ;;
            fork/dev-server/Dockerfile | fork/dev-server/compose.yaml) raise rebuild ;;
        esac

        case "$path" in
            fork/dev-server/Dockerfile | fork/dev-server/compose.yaml) dest="$BASE/${path#fork/dev-server/}" ;;
            fork/*) dest="" ;;
            *) dest="$DATA/$path" ;;
        esac
        if [ -n "$dest" ]; then
            if [ "$action" = copy ]; then
                mkdir -p "$(dirname "$dest")"
                cp "$IN/$path" "$dest"
            else
                rm -f "$dest"
            fi
        fi
    done < <(rsync -rc --delete --dry-run -i "$IN/" "$LAST/")
    if [ "$changed" -gt 20 ]; then echo "  ... and $((changed - 20)) more ($changed files in all)"; fi
    if [ "$default_configs" = 1 ]; then
        notes+=("defaultconfigs/ only reach newly created worlds; this world keeps data/world/serverconfig/.")
    fi
fi

if [ "$mode" != "$old_mode" ]; then
    echo "  pack mode: $old_mode -> $mode"
    raise restart
    touch_config=1
    notes+=("Switch the client to $mode too (main menu), or the client and server disagree.")
fi
echo "$mode" > "$mode_file"
if [ "$touch_config" = 1 ] && [ -d "$DATA/config-overrides/$mode_dir" ]; then
    # What a mode switch does: copy the mode's overrides over config/.
    cp -r "$DATA/config-overrides/$mode_dir/." "$DATA/config/"
fi

if [ "$with_mods" = 1 ]; then
    mkdir -p "$DATA/mods"
    mods_diff="$(rsync -rc --delete --dry-run -i "$MODS_IN/" "$DATA/mods/")"
    mods_changed="$(grep -cE '^(>f|\*deleting)' <<< "$mods_diff" || true)"
    if [ "$mods_changed" -gt 0 ]; then raise restart; changed=$((changed + mods_changed)); fi
    rsync -rc --delete "$MODS_IN/" "$DATA/mods/"
    echo "  mods: $mods_changed jar(s) added, changed or removed ($(find "$DATA/mods" -name '*.jar' | wc -l) in all)"
fi

# A forced action can add to what the changes need, never replace it with less.
if [ -n "$forced" ]; then raise "$forced"; fi

[ "$changed" = 0 ] && echo "  no file changes since the last push"
running="$(compose ps --status running -q mc 2>/dev/null || true)"
if [ -z "$running" ]; then
    need=start
    if ! ls "$DATA"/mods/*.jar > /dev/null 2>&1; then
        echo "No mods in $DATA/mods yet, so the server was not started. Run: push.sh --mods" >&2
        need=none
    fi
fi

since="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
LATEST_LOG="$DATA/logs/latest.log"
KJS_SERVER_LOG="$DATA/logs/kubejs/server.log"   # KubeJS starts this file afresh on every reload
KJS_STARTUP_LOG="$DATA/logs/kubejs/startup.log"
RELOAD_DONE='Server resource reload complete!'
reloads_before="$(grep -cF "$RELOAD_DONE" "$LATEST_LOG" 2>/dev/null || true)"
case "$need" in
    none)
        echo "No server-side action needed (client-only or no changes)." ;;
    reload)
        echo "Reloading (server_scripts and datapacks)..."
        compose exec -T mc rcon-cli reload ;;
    restart)
        echo "Restarting the server..."
        compose restart mc ;;
    rebuild | start)
        echo "Starting the server (building the image if needed)..."
        compose up -d --build ;;
esac

rm -f "$pending_file"
if [ -d "$IN" ]; then rsync -rc --delete "$IN/" "$LAST/"; fi

wait_for() { # pattern timeout_seconds
    local deadline=$((SECONDS + $2))
    while [ "$SECONDS" -lt "$deadline" ]; do
        # grep without -q reads to the end, so compose never dies of SIGPIPE and fails the pipeline.
        if compose logs --no-color --since "$since" mc 2>/dev/null | grep -E "$1" > /dev/null; then return 0; fi
        if [ -z "$(compose ps --status running -q mc 2>/dev/null)" ]; then echo "The server stopped. Read: push.sh --logs" >&2; return 1; fi
        sleep 1
    done
    echo "Timed out after $2 s waiting for: $1" >&2
    return 1
}

wait_reload() { # KubeJS logs this line to latest.log when a /reload finishes.
    local deadline=$((SECONDS + $1))
    while [ "$SECONDS" -lt "$deadline" ]; do
        if [ "$(grep -cF "$RELOAD_DONE" "$LATEST_LOG" 2>/dev/null || true)" -gt "$reloads_before" ]; then
            grep -oE 'Reloaded with .*' "$LATEST_LOG" | tail -1
            return 0
        fi
        sleep 0.5
    done
    echo "Timed out after $1 s waiting for the reload to finish" >&2
    return 1
}

status=0
if [ "$wait_ready" = 1 ]; then
    case "$need" in
        reload) wait_reload 300 || status=1 ;;
        restart | rebuild | start) wait_for 'Done \([0-9.]+s\)! For help' 900 || status=1 ;;
    esac
fi

report_errors() { # log_file
    [ -f "$1" ] || return 0
    local errors
    errors="$(grep -cE '\[(ERROR|FATAL)\]' "$1" || true)"
    echo "KubeJS $(basename "$1"): $errors error line(s)"
    if [ "$errors" -gt 0 ]; then grep -E '\[(ERROR|FATAL)\]' "$1" | tail -5 | cut -c1-300; fi
}
if [ "$wait_ready" = 1 ] && [ "$need" != none ]; then
    report_errors "$KJS_SERVER_LOG"
    [ "$need" != reload ] && report_errors "$KJS_STARTUP_LOG"
fi
for n in "${notes[@]+"${notes[@]}"}"; do echo "Note: $n"; done
echo "Action: $need"
exit "$status"
