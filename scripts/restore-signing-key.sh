#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p private-data
chmod 700 private-data
target=private-data/local-debug.keystore
if [ -e "$target" ]; then
    echo 'Signing key already exists; refusing to overwrite.' >&2
    exit 1
fi
umask 077
temporary=$(mktemp private-data/signing.XXXXXX)
trap 'rm -f "$temporary"' EXIT
pass_args=()
if [ "$#" -gt 0 ]; then pass_args=(-pass "file:$1"); fi
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -md sha256 \
    -in signing/local-debug.keystore.enc -out "$temporary" "${pass_args[@]}"
python3 - "$temporary" <<'PY'
from pathlib import Path
import hashlib,json,sys
expected=json.loads(Path('signing/BACKUP-MANIFEST.json').read_text())['original_keystore_sha256']
if hashlib.sha256(Path(sys.argv[1]).read_bytes()).hexdigest()!=expected:
    raise SystemExit('Restored keystore checksum mismatch; no key installed.')
PY
mv "$temporary" "$target"
echo 'Restored private-data/local-debug.keystore (excluded from Git).'
