#!/usr/bin/env bash
# Replaces the throwaway ci-out branch with the latest build results.
set -eu
[ -d ci-result ] || exit 0
cd ci-result
echo "$GITHUB_SHA" >sha.txt
git init -q -b ci-out
git config user.name "carbon-ci"
git config user.email "carbon-ci@users.noreply.github.com"
git add -A
git commit -qm "build results for $GITHUB_SHA"
auth=$(printf 'x-access-token:%s' "$TOKEN" | base64 -w0)
git -c "http.https://github.com/.extraheader=AUTHORIZATION: basic $auth" \
  push -qf "https://github.com/$GITHUB_REPOSITORY" ci-out
