#!/bin/sh
set -eu

CRED_DIR=/app/credentials
mkdir -p "$CRED_DIR"

if [ -n "${SAML_SP_KEY:-}" ]; then
  printf '%s\n' "$SAML_SP_KEY" > "$CRED_DIR/sp.key"
fi
if [ -n "${SAML_SP_CERT:-}" ]; then
  printf '%s\n' "$SAML_SP_CERT" > "$CRED_DIR/sp.crt"
fi

if [ ! -f "$CRED_DIR/sp.key" ] || [ ! -f "$CRED_DIR/sp.crt" ]; then
  echo "SAML SP PKCS#8 key and certificate must be present. Provide SAML_SP_KEY or mount the files." >&2
  exit 1
fi

export SERVER_PORT=8081
ENTITY_ID_ARG=""
if [ -n "${AZURE_SAML_ENTITY_ID:-}" ]; then
  ENTITY_ID_ARG="--spring.security.saml2.relyingparty.registration.azure.entity-id=${AZURE_SAML_ENTITY_ID}"
fi
java -jar /app/app.jar \
  --spring.web.resources.add-mappings=false \
  "--spring.security.saml2.relyingparty.registration.azure.signing.credentials[0].private-key-location=file:/app/credentials/sp.key" \
  "--spring.security.saml2.relyingparty.registration.azure.signing.credentials[0].certificate-location=file:/app/credentials/sp.crt" \
  ${ENTITY_ID_ARG} &
JAVA_PID=$!

i=0
while [ "$i" -lt 60 ]; do
  if ! kill -0 "$JAVA_PID" 2>/dev/null; then
    echo "Spring Boot exited before becoming ready." >&2
    exit 1
  fi
  if wget -q -O /dev/null http://127.0.0.1:8081/actuator/health/liveness 2>/dev/null; then
    break
  fi
  i=$((i + 1))
  sleep 2
done

nginx -g 'daemon off;'
