#!/usr/bin/env bash
# Pushes this repo's kubejs/, config/, defaultconfigs/ and config-overrides/ to the dev server on `ssh dev`,
# then reloads or restarts it as the changes need (remote-apply.sh decides). Run from Git Bash, or via push.ps1.
#
#   push.sh                       push and apply: /reload for server_scripts and kubejs/data, restart for
#                                 startup_scripts, kubejs/config, config/ and config-overrides/
#   push.sh --mode hard           switch the server's pack mode (normal, hard, expert) and restart
#   push.sh --restart | --reload  force that action
#   push.sh --no-wait             don't wait for the reload or restart to finish
#   push.sh --mods [game dir]     also sync mods/ from a game folder (the one holding mods/), client-only mods
#                                 left out (default: the monifactory-fork PolyMC instance; only read from)
#   push.sh --logs                print the error lines of the server's latest.log and KubeJS logs
#   push.sh --console             open an RCON console on the server (Ctrl+C to leave)
#
# What is pushed is what a commit would hold, uncommitted edits included: tracked and untracked-but-not-ignored
# files, with LF line endings. Files the client writes into the linked config/ folder are gitignored, so they stay
# out. config/fancymenu (client only) is skipped.
set -euo pipefail

HOST="${MONI_DEV_HOST:-dev}"
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DEFAULT_INSTANCE="/c/Users/mikha/AppData/Roaming/PolyMC/instances/monifactory-fork/minecraft"
t0="$(date +%s%N)"
elapsed() { awk -v a="$t0" -v b="$(date +%s%N)" 'BEGIN { printf "%.1f", (b - a) / 1e9 }'; }

remote_args=()
mods_dir=""
while [ $# -gt 0 ]; do
    case "$1" in
        --mode)
            case "${2:-}" in normal | hard | expert) ;; *) echo "--mode takes normal, hard or expert" >&2; exit 2 ;; esac
            remote_args+=(--mode "$2"); shift 2 ;;
        --restart | --reload | --no-wait) remote_args+=("$1"); shift ;;
        --mods)
            if [ -n "${2:-}" ] && [ "${2:0:2}" != "--" ]; then mods_dir="$2"; shift; else mods_dir="$DEFAULT_INSTANCE"; fi
            shift ;;
        --logs)
            ssh "$HOST" 'cd ~/monifactory-dev/data && for f in logs/latest.log logs/kubejs/startup.log logs/kubejs/server.log; do
                [ -f "$f" ] || continue
                echo "== $f: $(grep -cE "(/|\[)(ERROR|FATAL)\]" "$f") error line(s), last 15:"
                grep -E "(/|\[)(ERROR|FATAL)\]" "$f" | tail -15 | cut -c1-300
            done'
            exit ;;
        --console) exec ssh -t "$HOST" 'cd ~/monifactory-dev && docker compose exec mc rcon-cli' ;;
        -h | --help) sed -n '2,17p' "${BASH_SOURCE[0]}"; exit ;;
        *) echo "Unknown option: $1 (try --help)" >&2; exit 2 ;;
    esac
done

if [ -n "$mods_dir" ]; then
    [ -d "$mods_dir/mods" ] || { echo "No mods folder in '$mods_dir'" >&2; exit 1; }
    # The client-only mods are listed in build/index.ts (clientMods); the server build leaves those out too.
    mapfile -t client_mods < <(sed -n '/^const clientMods = \[/,/^\]/p' "$REPO/build/index.ts" | grep -o '"[^"]*"' | tr -d '"')
    [ "${#client_mods[@]}" -gt 0 ] || { echo "Could not read clientMods from build/index.ts" >&2; exit 1; }
    jars=()
    skipped=()
    for jar in "$mods_dir"/mods/*.jar; do
        name="$(basename "$jar")"
        lower="${name,,}"
        client=0
        for m in "${client_mods[@]}"; do [[ "$lower" == *"$m"* ]] && client=1 && break; done
        if [ "$client" = 1 ]; then skipped+=("$name"); else jars+=("$name"); fi
    done
    echo "Sending ${#jars[@]} mods (left out ${#skipped[@]} client-only: ${skipped[*]})"
    tar cf - -C "$mods_dir/mods" "${jars[@]}" |
        ssh "$HOST" 'B=$HOME/monifactory-dev; rm -rf "$B/mods-incoming" && mkdir -p "$B/mods-incoming" && tar xf - -C "$B/mods-incoming"'
    remote_args+=(--mods)
    echo "Mods sent in $(elapsed) s"
fi

cd "$REPO"
# Snapshot the working tree the way a commit would see it: a throwaway copy of the index, `git add -A`, then
# `git archive`. That leaves gitignored files out and normalizes line endings, so the CRLF rewrites a client launch
# makes to tracked configs don't count as changes.
paths=(kubejs config config-overrides defaultconfigs fork/dev-server)
index="$(git rev-parse --git-path dev-server.index)"
cp "$(git rev-parse --git-path index)" "$index"
GIT_INDEX_FILE="$index" git -c core.safecrlf=false add -A -- "${paths[@]}"
tree="$(GIT_INDEX_FILE="$index" git write-tree)"
git archive --format=tar.gz "$tree" -- "${paths[@]}" ':(exclude)config/fancymenu' |
    ssh "$HOST" "B=\$HOME/monifactory-dev; rm -rf \"\$B/incoming\" && mkdir -p \"\$B/incoming\" && tar xzmf - -C \"\$B/incoming\" &&
        bash \"\$B/incoming/fork/dev-server/remote-apply.sh\" ${remote_args[*]:-}"
echo "Push finished in $(elapsed) s"
