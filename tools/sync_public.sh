#!/usr/bin/env bash
# Publishes the current commit of the PRIVATE repository (CG_Painted_private, the source of truth,
# with the league bosses) to the PUBLIC repository (CG_Painted), without the boss code (the bosses are
# the hidden opponents of the leagues and must not be readable by players) and without docs/review/
# (reviewer exchanges and internal notes).
#
# Usage (from a clean checkout of the private repository):
#   tools/sync_public.sh <path to a checkout of the public repository> [branch, default main]
# Then review the commit made in the public checkout and push it.
#
# The public repository keeps everything else: referee, viewer, statements and their images
# (statement-assets/ is served from the public repository), tools, tests (the boss games skip
# themselves when the bosses are absent).
set -euo pipefail

PUBLIC=${1:?usage: tools/sync_public.sh <public checkout> [branch]}
BRANCH=${2:-main}
PRIVATE=$(git rev-parse --show-toplevel)

# Files that never leave the private repository.
EXCLUDED='^(config/level[0-9]+/Boss\.java|tools/bosses/Boss\.template\.java|docs/review/.*)$'

if [ -n "$(git -C "$PRIVATE" status --porcelain)" ]; then
    echo "The private checkout has uncommitted changes: commit them first." >&2
    exit 1
fi
git -C "$PUBLIC" checkout -q "$BRANCH"
if [ -n "$(git -C "$PUBLIC" status --porcelain)" ]; then
    echo "The public checkout has uncommitted changes." >&2
    exit 1
fi

# Replace the public tree by the private one, minus the excluded files.
git -C "$PUBLIC" ls-files -z | (cd "$PUBLIC" && xargs -0 -r rm -f)
git -C "$PRIVATE" ls-files | grep -Ev "$EXCLUDED" | while IFS= read -r file; do
    mkdir -p "$PUBLIC/$(dirname "$file")"
    cp -p "$PRIVATE/$file" "$PUBLIC/$file"
done
find "$PUBLIC" -mindepth 1 -type d -empty -not -path "$PUBLIC/.git*" -delete

if git -C "$PUBLIC" ls-files --others --cached | grep -Eq "$EXCLUDED"; then
    echo "Boss code found in the public tree: aborting." >&2
    exit 1
fi

git -C "$PUBLIC" add -A
if git -C "$PUBLIC" diff --cached --quiet; then
    echo "Public repository already up to date."
    exit 0
fi
SUBJECT=$(git -C "$PRIVATE" log -1 --format=%s)
COMMIT=$(git -C "$PRIVATE" rev-parse --short HEAD)
git -C "$PUBLIC" commit -q -m "$SUBJECT" -m "Synced from the private repository (commit $COMMIT), league bosses excluded."
echo "Committed in $PUBLIC ($BRANCH). Review it, then push."
