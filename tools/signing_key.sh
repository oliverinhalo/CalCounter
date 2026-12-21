#!/usr/bin/env bash
# Puts the signing key where app/build.gradle.kts looks for it (calcounter.jks and keystore.properties, both ignored by git).
#
#   signing_key.sh throwaway   makes a key that is only good for testing
#   signing_key.sh release     finds the real key, or makes it before the very first release
#
# Android only installs an update that is signed with the same key as the app it replaces, so the key must never change
# once something has been released. The real key comes from the repository secrets SIGNING_KEYSTORE_BASE64 and
# SIGNING_PASSWORD when they are set. Otherwise it is kept in a draft release, which only people who can push to the
# repository can see.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

readonly KEYSTORE=calcounter.jks
readonly DRAFT=signing-key

make_key() {
    local password
    password=$(openssl rand -hex 24)
    [[ -z ${GITHUB_ACTIONS:-} ]] || echo "::add-mask::$password"
    PASSWORD=$password keytool -genkeypair -keystore "$KEYSTORE" -storetype PKCS12 -alias calcounter -keyalg RSA -keysize 4096 \
        -validity 12000 -dname "CN=CalCounter" -storepass:env PASSWORD
    write_properties "$password"
}

write_properties() {
    printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=calcounter\nkeyPassword=%s\n' "$KEYSTORE" "$1" "$1" > keystore.properties
}

release_key() {
    if [[ -n ${SIGNING_KEYSTORE_BASE64:-} ]]; then
        base64 -d <<< "$SIGNING_KEYSTORE_BASE64" > "$KEYSTORE"
        write_properties "${SIGNING_PASSWORD:?SIGNING_PASSWORD is not set}"
        return
    fi

    local releases
    releases=$(gh api --paginate "repos/$GITHUB_REPOSITORY/releases?per_page=100" --jq '.[] | "\(.draft) \(.tag_name)"')
    if grep -qx "false $DRAFT" <<< "$releases"; then
        echo "::error::The release '$DRAFT' has been published, so its key is no longer secret. Delete it and see tools/signing_key.sh." >&2
        exit 1
    elif grep -qx "true $DRAFT" <<< "$releases"; then
        gh release download "$DRAFT" --repo "$GITHUB_REPOSITORY" --pattern "$KEYSTORE" --pattern keystore.properties
        echo "::add-mask::$(sed -n 's/^storePassword=//p' keystore.properties)"
    elif grep -q "^false v" <<< "$releases"; then
        echo "::error::The signing key is missing. A new one would stop installed copies from updating. Restore it as SIGNING_KEYSTORE_BASE64 and SIGNING_PASSWORD." >&2
        exit 1
    else
        make_key
        gh release create "$DRAFT" "$KEYSTORE" keystore.properties --repo "$GITHUB_REPOSITORY" --draft \
            --title "App signing key: never publish or delete this draft" \
            --notes "Every CalCounter release is signed with this key. Without it, installed copies can't be updated. Only people who can push to this repository can see a draft. To keep the key in repository secrets instead, see tools/signing_key.sh."
    fi
}

case ${1:-} in
    throwaway) make_key ;;
    release) release_key ;;
    *) echo "usage: $0 throwaway|release" >&2; exit 2 ;;
esac
