#!/usr/bin/env bash
# Shows the useful part of a failed build log as an annotation on the commit.
msg=$({ grep -nE "error:|error\[|FAILED|failed|What went wrong|Could not|Exception|symbol:|location:|panicked" "$1" | head -40; echo ---; tail -n 20 "$1"; } | head -c 6000)
msg=${msg//'%'/%25}
msg=${msg//$'\r'/}
msg=${msg//$'\n'/%0A}
echo "::error title=$1::$msg"
exit 1
