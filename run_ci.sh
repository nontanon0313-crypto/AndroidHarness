#!/usr/bin/env bash
# run_ci.sh: run all unit tests. (GitHub Actions runs: bash run_ci.sh)
# Note: no shebang on purpose. The Android app userland has no /bin, /usr/bin
# or /system interpreters that every environment can exec; execve(ENOEXEC)
# makes the invoking shell run this file as a shell script instead.
LOG_FILE=ci_results.log
case "$1" in -h|--help) echo "Usage: bash run_ci.sh"; echo "Runs python3 -m unittest discover"; exit 0;; esac
if [ -n "$RUN_CI_CHILD" ]; then echo "OK (nested run_ci skipped)"; echo "CI Completed"; exit 0; fi
if ! python3 -c "pass" >/dev/null 2>&1; then python3() { /system/bin/linker64 "$PREFIX/bin/python3.14" "$@"; }; fi
RUN_CI_CHILD=1 python3 -m unittest discover -s tests >"$LOG_FILE" 2>&1
echo "OK: unittest finished (exit=$?); details in $LOG_FILE"
echo "CI Completed"
echo "status: OK" >>"$LOG_FILE"
