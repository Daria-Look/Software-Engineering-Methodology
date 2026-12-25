#!/bin/sh
set -eu

cd /config
umask 077
for entry in .[!.]* ..?* *; do
    if [ ! -e "$entry" ] && [ ! -L "$entry" ]; then continue; fi
    case "$entry" in
        postgres.password|database.password|admin.password|jwt.key|tls.password|server.p12|server.crt)
            if [ -f "$entry" ] && [ ! -L "$entry" ]; then continue; fi ;;
    esac
    echo "Use a separate empty directory for DIMS_CONFIG_DIR." >&2
    exit 1
done
if [ -e server.p12 ]; then
    for key in postgres.password database.password admin.password jwt.key tls.password server.p12; do
        if [ ! -s "$key" ]; then
            echo "Incomplete configuration. Restore $key before continuing." >&2
            exit 1
        fi
    done
fi
chmod 700 .

# Individual files are mounted as read-only secrets for different container users.
secret() {
    if [ ! -s "$1" ]; then
        head -c 36 /dev/urandom | base64 > "$1.tmp"
        mv "$1.tmp" "$1"
    fi
    chmod 444 "$1"
}

secret postgres.password
secret database.password
secret admin.password
secret jwt.key
secret tls.password

if [ ! -s server.p12 ]; then
    keytool -genkeypair -alias casebook -keyalg RSA -keysize 3072 \
        -storetype PKCS12 -keystore server.p12 -storepass:file tls.password \
        -dname "CN=localhost" -ext "SAN=DNS:localhost,IP:127.0.0.1" \
        -ext "EKU=serverAuth" -validity 365 -noprompt
fi
keytool -exportcert -alias casebook -keystore server.p12 -storepass:file tls.password \
    -rfc > server.crt.tmp
mv server.crt.tmp server.crt
chmod 444 server.p12 server.crt
echo "Local credentials and certificate are ready."
