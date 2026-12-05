#!/usr/bin/env python3
"""Create local RS256 development tokens; never print token values."""
import argparse
import base64
import json
import os
from pathlib import Path
import subprocess
import time

BASE = Path(__file__).resolve().parents[1]
LOCAL = BASE / ".local"
USERS = {"member": 900001, "author": 900002, "leader": 900003,
         "clergy": 900004, "intercessor": 900005}


def encode(value):
    return base64.urlsafe_b64encode(value).rstrip(b"=")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--hours", type=int, default=12)
    args = parser.parse_args()
    if not 1 <= args.hours <= 168:
        parser.error("--hours must be between 1 and 168")
    LOCAL.mkdir(mode=0o700, exist_ok=True)
    private = LOCAL / "jwt-private.pem"
    public = LOCAL / "jwt-public.pem"
    if not private.exists():
        subprocess.run(["openssl", "genpkey", "-algorithm", "RSA", "-pkeyopt",
                        "rsa_keygen_bits:2048", "-out", str(private)],
                       check=True, capture_output=True)
        os.chmod(private, 0o600)
    subprocess.run(["openssl", "pkey", "-in", str(private), "-pubout", "-out", str(public)],
                   check=True, capture_output=True)
    now = int(time.time())
    tokens = {}
    for role, user_id in USERS.items():
        header = encode(json.dumps({"alg": "RS256", "typ": "JWT"}).encode())
        payload = encode(json.dumps({"iss": "http://localhost:8080", "aud": ["ubique-prayer-local"],
                                     "sub": str(user_id), "iat": now,
                                     "exp": now + args.hours * 3600}).encode())
        content = header + b"." + payload
        signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", str(private)],
                                   input=content, check=True, capture_output=True).stdout
        tokens[role] = {"userId": user_id, "accessToken": (content + b"." + encode(signature)).decode()}
    target = LOCAL / "tokens.json"
    # Create with restrictive permissions before writing bearer credentials.
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w") as output:
        json.dump({"expiresAt": now + args.hours * 3600, "users": tokens}, output, indent=2)
    os.chmod(target, 0o600)
    print(f"Local tokens saved to {target} (valid for {args.hours} hours)")


if __name__ == "__main__":
    main()
