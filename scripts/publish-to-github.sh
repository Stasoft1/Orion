#!/usr/bin/env bash
# Publish Orion to GitHub (github.com/Stasoft1/Orion).
#
# Usage:
#   ./scripts/publish-to-github.sh <github-personal-access-token> [repository-name]
#
# The token needs the "repo" scope (fine-grained: "Contents: read/write" and
# "Administration: read/write" for repository creation). The token is used for
# this single push and is never written to disk or committed.
set -euo pipefail

TOKEN="${1:-}"
REPO_NAME="${2:-Orion}"
OWNER="Stasoft1"
BRANCH="main"
REMOTE_URL="https://x-access-token:${TOKEN}@github.com/${OWNER}/${REPO_NAME}.git"

if [[ -z "$TOKEN" ]]; then
  echo "Usage: $0 <github-personal-access-token> [repository-name]" >&2
  exit 1
fi

cd "$(dirname "$0")/.."

cleanup() { git remote remove publish 2>/dev/null || true; }
trap cleanup EXIT

if [[ -z "$(git config user.name)" ]]; then git config user.name "Stasoft1"; fi
if [[ -z "$(git config user.email)" ]]; then git config user.email "Stasoft1@users.noreply.github.com"; fi

echo "==> Creating repository ${OWNER}/${REPO_NAME} if missing"
http_code="$(curl -sS -o /tmp/orion-repo-create.json -w '%{http_code}' \
  -H "Authorization: Bearer ${TOKEN}" -H "Accept: application/vnd.github+json" \
  "https://api.github.com/user/repos" \
  -d "{\"name\":\"${REPO_NAME}\",\"description\":\"Orion — автономный голосовой помощник для Android с открытым API\",\"private\":false,\"auto_init\":false}")"

case "$http_code" in
  201) echo "    created" ;;
  422) echo "    already exists" ;;
  401) echo "ERROR: token rejected (401). Check the token value and scopes." >&2
       cat /tmp/orion-repo-create.json >&2; exit 1 ;;
  *)   echo "ERROR: GitHub API returned HTTP ${http_code}" >&2
       cat /tmp/orion-repo-create.json >&2; exit 1 ;;
esac

git remote add publish "$REMOTE_URL"

echo "==> Pushing branch ${BRANCH}"
git push -u publish "HEAD:refs/heads/${BRANCH}"

echo "==> Pushing tags"
git push publish --tags || true

cleanup
trap - EXIT

echo
echo "Done: https://github.com/${OWNER}/${REPO_NAME}"
