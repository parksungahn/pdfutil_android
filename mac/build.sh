#!/bin/bash
set -eu
cd "$(dirname "$0")"
app="build/bundle/PDF Util.app"
dest="$app/Contents"
mkdir -p build
swiftc -parse-as-library -O -target "$(uname -m)-apple-macosx13.0" PDFUtil.swift -o build/PDFUtil
rm -rf "$app"
mkdir -p "$dest/MacOS" "$dest/Resources"
cp build/PDFUtil "$dest/MacOS/"
swiftc -O -target "$(uname -m)-apple-macosx13.0" Recognize.swift -o "$dest/MacOS/Recognize"
cp -R ../library/build/runtime "$dest/Resources/engine"
"$JAVA_HOME/bin/jlink" --add-modules java.desktop,java.logging,java.management,jdk.charsets,jdk.localedata --no-man-pages --no-header-files --strip-debug --output "$dest/Resources/jre"
cp Info.plist "$dest/"
codesign --force --deep --sign - "$app"
