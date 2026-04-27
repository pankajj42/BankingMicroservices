#!/usr/bin/env bash
set -euo pipefail

mkdir -p keys

# Generate RSA 2048-bit private key in PKCS#8 format (required by Java KeyFactory / NimbusJwtEncoder)
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/private.pem

# Extract public key in X.509 SubjectPublicKeyInfo format
openssl pkey -in keys/private.pem -pubout -out keys/public.pem

echo "RSA key pair generated:"
echo "  Private key (PKCS#8): ./keys/private.pem"
echo "  Public key (X.509):   ./keys/public.pem"
