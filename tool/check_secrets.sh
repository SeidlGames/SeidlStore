#!/bin/sh
# Refuses the Seidl key and its passwords in git. Two modes:
#   tool/check_secrets.sh --staged   what the next commit would add (the pre-commit hook)
#   tool/check_secrets.sh            everything tracked (the Catalogue workflow)
# Exit 1 with the offending lines when a file name looks like a key or a credentials file, or a
# line sets storePassword / keyPassword outside a *.example template. Standard tools only.
set -u
cd "$(git rev-parse --show-toplevel)" || exit 2

names_pattern='(^|/)(keystore|key)\.properties$|\.(jks|keystore|p12|pfx|pem|key)$'
lines_pattern='^(export[[:space:]]+)?(storePassword|keyPassword|SEIDL_KS_PASS|SEIDL_KEY_PASS)[[:space:]]*='

if [ "${1:-}" = "--staged" ]; then
    names=$(git diff --cached --name-only --diff-filter=ACMR | grep -E "$names_pattern" | grep -vE '\.example$')
    lines=$(git diff --cached -U0 --diff-filter=ACMR -- . ':(exclude)*.example' | grep -E "^\+${lines_pattern#^}" | grep -vE '=[[:space:]]*(THE_[A-Z_]+|env:[A-Z_]+|\$|"\$|\x27\$)')
    what="staged for this commit"
else
    names=$(git ls-files | grep -E "$names_pattern" | grep -vE '\.example$')
    lines=$(git grep -n -E "$lines_pattern" -- . ':(exclude)*.example' | grep -vE '=[[:space:]]*(THE_[A-Z_]+|env:[A-Z_]+|\$|"\$|\x27\$)')
    what="tracked in this repository"
fi

status=0
if [ -n "$names" ]; then
    echo "check_secrets: files that look like a key or credentials are $what:" >&2
    echo "$names" | sed 's/^/  /' >&2
    status=1
fi
if [ -n "$lines" ]; then
    echo "check_secrets: lines that set a password are $what:" >&2
    # Where, never what: this output ends up in chats and in the public workflow log.
    echo "$lines" | sed 's/=.*/= (value not shown)/; s/^/  /' >&2
    status=1
fi
[ $status -eq 0 ] && echo "check_secrets: no key or password $what"
exit $status
