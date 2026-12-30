#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
android/gradlew :library:runtime
exec php -d upload_max_filesize=20M -d post_max_size=22M -d display_errors=0 -S 127.0.0.1:8791 -t pdfutil_php/public
