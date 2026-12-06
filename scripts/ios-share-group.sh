#!/usr/bin/env bash
# Names the folder the app and its widgets share in an app built with signing off. A sideloading tool reads the name from a signature, even one of no one, and signs again with the account of the person.
set -euo pipefail

app="$1"
group=$(/usr/libexec/PlistBuddy -c 'Print :SumizuriAppGroup' "$app/Info.plist")
rights=$(mktemp)
trap 'rm -f "$rights"' EXIT
cat > "$rights" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>com.apple.security.application-groups</key>
	<array>
		<string>$group</string>
	</array>
</dict>
</plist>
PLIST

# The widgets come first, since the signature of the app covers theirs.
codesign --force --sign - --entitlements "$rights" "$app/PlugIns/SumizuriWidgets.appex"
codesign --force --sign - --entitlements "$rights" "$app"
