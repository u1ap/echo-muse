#!/bin/bash
# macOS: register the SDK token on the clipboard with the device, then open BLE pairing.
# The token is never printed or passed as a process argument on the Mac.
set -u
RECEIVER="am broadcast --include-stopped-packages -n jp.nuits.echomuse/.service.AdminCommandReceiver -a jp.nuits.echomuse"

fail() { echo "$1" >&2; exit 1; }

token=$(pbpaste | tr -d '[:space:]')
[[ $token =~ ^mgst_[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$ ]] ||
    fail "The clipboard does not contain a valid SDK token (${#token} characters). Copy the 48-character mgst_... token issued at gadgets.muse.ai."
[[ $(adb get-state 2>/dev/null) == device ]] ||
    fail "No device found over adb. Connect exactly one device with USB debugging enabled."

out=$(printf "%s.ACTION_SET_TOKEN --es token '%s'\n" "$RECEIVER" "$token" | adb shell 2>&1)
unset token
[[ $out == *"result=0"* && $out == *'data="OK:'* ]] ||
    fail "Failed to set the SDK token. Make sure Echo Muse is installed."
echo "SDK token registered."

# An open pairing session keeps the old token, so always reopen it.
out=$(adb shell "$RECEIVER.ACTION_START_PAIRING" </dev/null 2>&1)
echo "${out##*$'\n'}"
[[ $out == *"result=0"* && $out == *'data="OK:'* ]] || fail "Failed to open BLE pairing."
