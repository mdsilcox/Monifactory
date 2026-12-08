#!/usr/bin/env bash
# The spec section 8 check harness for the fork's resource systems, as one command. Run it via run.ps1 or Git Bash.
#
#   run.sh [--baseline [<ref>]] [--mode normal|hard|expert|all] [--mods <game dir>] [--checks-only]
#   run.sh --serve [--mode normal|hard|expert] [--mods <game dir>]
#   run.sh --selftest
#
# --serve instead starts one test server (default Normal) with the test pieces on 127.0.0.1:25565, builds the sample
# rigs from fork/test-instance/build-rig.txt and leaves it running for a test client (fork/test-instance/).
# --selftest proves the checks still catch what they are for, on doctored copies of the last Normal dumps (selftest.py).
#
# For each pack mode (default: all three) it boots a throwaway dedicated server in local Docker twice, with
# doForkResources off and on, dumps recipes, ore veins, bedrock deposits and fluid veins
# (zz_forkres_dump.js), then runs checks.py on the dumps (in Docker, Python 3.12). Output and the report go to
# $FORKRES_HARNESS_DIR/out (default %TEMP%\forkres-harness\out); the exit code is the checks' result.
# --baseline [<ref>] (ref default main; the command lanes submit with) also boots <ref> as it is, first, and makes
# it the "before" of the checks: that catches what the branch registers at startup whatever the flag (new
# materials and their recipes, changed material flags, ungated fluid veins), which both of its own boots share.
#
# What it boots is the working tree as a commit would see it (uncommitted edits included, ignored files left out),
# the server mods from <game dir>/mods (default: the monifactory-fork PolyMC instance, read only) minus client-only
# mods, and the companion mod from fork/mod/build/libs (build it first with fork/mod/build.ps1).
# The server lives in the Docker volume forkres-harness-data and never touches the dev server or an instance.
# About 2 minutes per boot once Forge is installed (the first boot installs it).
set -euo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
MODS_FROM="/c/Users/mikha/AppData/Roaming/PolyMC/instances/monifactory-fork/minecraft"
# Not under %LOCALAPPDATA%: a sandboxed app (Claude Desktop) may virtualize writes there, and Docker would see nothing.
WORK="${FORKRES_HARNESS_DIR:-$(cygpath -u "$TEMP")/forkres-harness}"
IMAGE=forkres-harness:local
VOLUME=forkres-harness-data
NAME=forkres-harness
modes=(normal hard expert)
checks_only=0
serve_mode=0
selftest=0
baseline=""
while [ $# -gt 0 ]; do
    case "$1" in
        --mode)
            case "${2:-}" in normal | hard | expert) modes=("$2") ;; all) ;; *) echo "--mode takes normal, hard, expert or all" >&2; exit 2 ;; esac
            shift 2 ;;
        --mods) MODS_FROM="$2"; shift 2 ;;
        --checks-only) checks_only=1; shift ;;
        --serve) serve_mode=1; shift ;;
        --selftest) selftest=1; shift ;;
        --baseline)
            if [ $# -ge 2 ] && [[ "$2" != --* ]]; then baseline="$2"; shift 2; else baseline=main; shift; fi ;;
        -h | --help) sed -n '2,24p' "${BASH_SOURCE[0]}"; exit ;;
        *) echo "Unknown option: $1 (try --help)" >&2; exit 2 ;;
    esac
done
export MSYS_NO_PATHCONV=1   # docker gets Windows paths from cygpath -w; don't let Git Bash rewrite /data etc.
win() { cygpath -w "$1"; }
OUT="$WORK/out"
t0=$SECONDS
log() { printf '[%4ds] %s\n' $((SECONDS - t0)) "$*"; }

stage_server() { # mode flag(on|off|dev|base): a snapshot, set up as a pack mode switch would, into the volume with a fresh world
    local mode="$1" flag="$2" mode_dir stage="$WORK/stage" snapshot="$WORK/snapshot.tar"
    case "$mode" in hard) mode_dir=hardmode ;; *) mode_dir="$mode" ;; esac
    [ "$flag" = base ] && snapshot="$WORK/base.tar"   # the baseline ref as it is: its own flag state
    rm -rf "$stage" && mkdir -p "$stage"
    tar xf "$snapshot" -C "$stage"
    # What a pack mode switch does: the mode's overrides over config/, and packmode.json.
    cp -r "$stage/config-overrides/$mode_dir/." "$stage/config/"
    printf '{"mode": "%s"}\n' "${mode^}" > "$stage/config/packmode.json"
    if [ "$flag" = off ]; then
        local pm="$stage/kubejs/startup_scripts/_packmode.js"
        [ "$(grep -cx 'global.doForkResources = true;' "$pm")" = 1 ] ||
            { echo "Expected one line 'global.doForkResources = true;' in _packmode.js" >&2; exit 1; }
        sed -i 's/^global.doForkResources = true;$/global.doForkResources = false;/' "$pm"
    fi
    if [ "$flag" = dev ]; then
        # The test pieces (sample rig); the client needs the same file (fork/test-instance/new-instance.ps1).
        mkdir -p "$stage/kubejs/config"
        echo '{"note": "Test server: turns on the resource systems test pieces."}' > "$stage/kubejs/config/forkres_dev.json"
    else
        cp "$REPO/fork/resource-checks/zz_forkres_dump.js" "$stage/kubejs/server_scripts/"
        mkdir -p "$stage/kubejs/forkres_dump"   # JsonIO.write does not make folders
        cp "$REPO/fork/tools/casings.json" "$stage/kubejs/forkres_casings.json"
    fi
    docker run --rm -v "$VOLUME:/data" -v "$(win "$stage"):/stage:ro" alpine:3.20 sh -c \
        'rm -rf /data/world /data/kubejs /data/config /data/config-overrides /data/defaultconfigs /data/logs &&
         cp -r /stage/kubejs /stage/config /stage/config-overrides /stage/defaultconfigs /data/ &&
         chown -R 1000:1000 /data/kubejs /data/config /data/config-overrides /data/defaultconfigs'
}

start_server() { # extra docker run arguments
    docker rm -f "$NAME" > /dev/null 2>&1 || true   # kept after it stops (no --rm), so its log can be read
    docker run -d --name "$NAME" -v "$VOLUME:/data" "$@" \
        -e MEMORY=6G -e LEVEL_TYPE=lostcities:lostcity -e ONLINE_MODE=FALSE -e MAX_TICK_TIME=-1 \
        -e VIEW_DISTANCE=8 -e SIMULATION_DISTANCE=4 -e SPAWN_PROTECTION=0 -e STOP_DURATION=60 \
        -e GENERATE_STRUCTURES=false -e SPAWN_MONSTERS=false -e MODE=creative \
        "$IMAGE" > /dev/null
}

wait_for() { # command...: 0 once it succeeds, 1 if the server crashed or stopped first, 2 after 20 minutes
    local deadline=$((SECONDS + 1200))
    until "$@" > /dev/null 2>&1; do
        if ! docker ps -q -f "name=^$NAME$" | grep -q .; then return 1; fi
        # A failed mod load leaves the container up with no server in it; don't wait out the deadline.
        if docker logs --tail 200 "$NAME" 2>&1 | grep -qE 'Failed to start the minecraft server|This crash report has been saved'; then
            return 1
        fi
        if [ $SECONDS -gt $deadline ]; then return 2; fi
        sleep 3
    done
}

boot() { # what (for messages) ready-command...: start the server, wait until ready-command succeeds; one retry
    local what="$1" attempt status
    shift
    for attempt in 1 2; do
        start_server "${extra_run_args[@]}"
        status=0
        wait_for "$@" || status=$?
        [ "$status" = 0 ] && return 0
        docker logs --tail 40 "$NAME" 2>&1 | grep -vE '^\s+at ' | tail -15 >&2
        docker stop "$NAME" > /dev/null 2>&1 || true
        [ "$status" = 2 ] && { echo "$what: timed out" >&2; exit 1; }
        if docker logs --tail 200 "$NAME" 2>&1 | grep -q 'KubeJS startup script'; then
            echo "$what: KubeJS startup script errors (not a race, so no retry); see the volume's logs/kubejs/startup.log" >&2
            exit 1
        fi
        # Mod loading is threaded and some mods race (Extreme Sound Muffler once threw ConcurrentModificationException).
        [ "$attempt" = 1 ] && log "$what: the server crashed while starting; trying once more"
    done
    echo "$what: the server crashed twice; logs above" >&2
    exit 1
}

serve() { # mode: start a test server with the test pieces on 127.0.0.1:25565, build the rigs, leave it running
    local mode="$1"
    stage_server "$mode" dev
    log "serve/$mode: starting the server on 127.0.0.1:25565"
    extra_run_args=(-p 127.0.0.1:25565:25565)
    boot "serve/$mode" docker exec "$NAME" rcon-cli list
    log "serve/$mode: up, building the rigs (fork/test-instance/build-rig.txt)"
    grep -vE '^\s*(#|$)' "$REPO/fork/test-instance/build-rig.txt" | while IFS= read -r cmd; do
        printf '  /%s -> %s\n' "$cmd" "$(docker exec "$NAME" rcon-cli "$cmd" | tr -d '\r' | head -c 160)"
    done
    log "serve/$mode: ready. Join 127.0.0.1:25565 (Direct Connection, not localhost); console: docker exec -it $NAME rcon-cli; stop: docker stop $NAME"
}

boot_and_dump() { # mode flag(on|off|base)
    local mode="$1" flag="$2"
    stage_server "$mode" "$flag"
    log "$mode/$flag: starting the server"
    extra_run_args=()
    boot "$mode/$flag" docker exec "$NAME" test -f /data/kubejs/forkres_dump/done.json
    log "$mode/$flag: dump written, stopping"
    local dest="$OUT/$mode/$flag"
    rm -rf "$dest" && mkdir -p "$dest"
    docker exec "$NAME" rcon-cli stop > /dev/null 2>&1 || true
    docker wait "$NAME" > /dev/null 2>&1 || true
    docker rm "$NAME" > /dev/null 2>&1 || true
    docker run --rm -v "$VOLUME:/data:ro" -v "$(win "$dest"):/dest" alpine:3.20 sh -c \
        'cp /data/kubejs/forkres_dump/*.json /dest/ && mkdir -p /dest/logs &&
         cp /data/logs/latest.log /data/logs/kubejs/startup.log /data/logs/kubejs/server.log /dest/logs/ 2>/dev/null; true'
    local errors
    errors="$(cat "$dest/logs/startup.log" "$dest/logs/server.log" 2> /dev/null | grep -cE '\[(ERROR|FATAL)\]' || true)"
    log "$mode/$flag: done ($errors KubeJS error lines; logs in $dest/logs)"
}

mkdir -p "$WORK" "$OUT"
if [ "$selftest" = 1 ]; then
    docker run --rm -v "$(win "$OUT"):/out" -v "$(win "$REPO"):/repo:ro" python:3.12-slim \
        python /repo/fork/resource-checks/selftest.py /out /repo
    exit
fi
if [ "$checks_only" = 0 ]; then
    jar="$(ls "$REPO"/fork/mod/build/libs/forkres-*.jar 2> /dev/null | grep -v -- '-sources' | head -1 || true)"
    [ -n "$jar" ] || { echo "No companion mod jar: run fork/mod/build.ps1 first" >&2; exit 1; }
    [ -d "$MODS_FROM/mods" ] || { echo "No mods folder in '$MODS_FROM'" >&2; exit 1; }
    docker rm -f "$NAME" > /dev/null 2>&1 || true

    log "building the server image (the dev server's Dockerfile)"
    docker build -q -t "$IMAGE" "$(win "$REPO/fork/dev-server")" > /dev/null

    # Server mods: the instance's jars minus client-only ones (the same list push.sh and the build tool use).
    mapfile -t client_mods < <(sed -n '/^const clientMods = \[/,/^\]/p' "$REPO/build/index.ts" | grep -o '"[^"]*"' | tr -d '"')
    [ "${#client_mods[@]}" -gt 0 ] || { echo "Could not read clientMods from build/index.ts" >&2; exit 1; }
    rm -rf "$WORK/mods" && mkdir -p "$WORK/mods"
    for f in "$MODS_FROM"/mods/*.jar; do
        lower="$(basename "$f")"; lower="${lower,,}"
        skip=0
        for m in "${client_mods[@]}"; do [[ "$lower" == *"$m"* ]] && skip=1 && break; done
        case "$lower" in forkres-*) skip=1 ;; esac
        [ "$skip" = 1 ] || cp "$f" "$WORK/mods/"
    done
    cp "$jar" "$WORK/mods/"
    docker volume create "$VOLUME" > /dev/null   # the server runs as uid 1000; the copies below run as root, so chown
    docker run --rm -v "$VOLUME:/data" -v "$(win "$WORK/mods"):/mods:ro" alpine:3.20 sh -c \
        'rm -rf /data/mods && cp -r /mods /data/mods && chown -R 1000:1000 /data/mods'
    log "mods: $(ls "$WORK/mods" | wc -l) jars, with $(basename "$jar")"

    # The working tree as a commit would see it (see fork/dev-server/push.sh).
    cd "$REPO"
    index="$(git rev-parse --git-path forkres-harness.index)"
    cp "$(git rev-parse --git-path index)" "$index"
    GIT_INDEX_FILE="$index" git -c core.safecrlf=false add -A -- kubejs config config-overrides defaultconfigs
    tree="$(GIT_INDEX_FILE="$index" git write-tree)"
    rm -f "$index"
    git archive --format=tar -o "$(win "$WORK/snapshot.tar")" "$tree" -- kubejs config config-overrides defaultconfigs ':(exclude)config/fancymenu'
    if [ -n "$baseline" ]; then
        base_commit="$(git rev-parse --verify --quiet "$baseline^{commit}")" ||
            { echo "--baseline: '$baseline' is not a commit here (fetch it first?)" >&2; exit 2; }
        git archive --format=tar -o "$(win "$WORK/base.tar")" "$base_commit" -- kubejs config config-overrides defaultconfigs ':(exclude)config/fancymenu'
        log "baseline: $baseline ($(git log -1 --format='%h %s' "$base_commit"))"
    fi

    if [ "$serve_mode" = 1 ]; then
        [ "${#modes[@]}" = 1 ] || modes=(normal)
        serve "${modes[0]}"
        exit 0
    fi
    for mode in "${modes[@]}"; do
        rm -rf "$OUT/$mode/base"   # never compare against a baseline from an earlier run
        if [ -n "$baseline" ]; then
            boot_and_dump "$mode" base
            printf '%s %s\n' "$baseline" "$base_commit" > "$OUT/$mode/base/ref.txt"
        fi
        boot_and_dump "$mode" off
        boot_and_dump "$mode" on
    done
fi

# The base for check 5: each mode's gtceu.yaml on the baseline ref (default main).
cd "$REPO"
mkdir -p "$OUT/base"
for mode in "${modes[@]}"; do
    case "$mode" in hard) mode_dir=hardmode ;; *) mode_dir="$mode" ;; esac
    yaml_ref="${baseline:-main}"
    if [ -n "$baseline" ]; then
        # The base dumps must come from the ref asked for, at its current commit: refuse a stale or other baseline.
        [ -f "$OUT/$mode/base/ref.txt" ] ||
            { echo "--baseline: no baseline dumps for $mode in $OUT (run without --checks-only first)" >&2; exit 2; }
        read -r booted_ref booted_commit < "$OUT/$mode/base/ref.txt"
        want_commit="$(git rev-parse --verify --quiet "$baseline^{commit}")" ||
            { echo "--baseline: '$baseline' is not a commit here (fetch it first?)" >&2; exit 2; }
        if [ "$booted_commit" != "$want_commit" ]; then
            echo "--baseline: the $mode baseline dumps were booted from $booted_ref ($booted_commit), but $baseline" \
                "is now $want_commit; run again without --checks-only" >&2
            exit 2
        fi
        yaml_ref="$booted_commit"
    fi
    git show "$yaml_ref:config-overrides/$mode_dir/gtceu.yaml" > "$OUT/base/$mode.gtceu.yaml"
done

log "running the checks"
rm -f "$OUT/report.txt"   # if the checks never run, no earlier report may stand in for this run
status=0
docker run --rm -v "$(win "$REPO"):/repo:ro" -v "$(win "$OUT"):/out" python:3.12-slim \
    python /repo/fork/resource-checks/checks.py /out ${baseline:+--baseline "$baseline"} "${modes[@]}" || status=$?
log "report: $OUT/report.txt"
exit "$status"
