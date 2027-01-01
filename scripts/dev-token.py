#!/usr/bin/env python3
"""Generate local HS256 developer tokens using the same issuer as social login; never print secrets."""
import argparse
import base64
import hashlib
import hmac
import json
import os
from pathlib import Path
import time

BASE = Path(__file__).resolve().parents[1]
USERS = {'member':900001,'author':900002,'leader':900003,'clergy':900004,'intercessor':900005,'assistant':900006}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--hours',type=int,default=12)
    args=parser.parse_args()
    if not 1 <= args.hours <= 168: parser.error('--hours must be between 1 and 168')
    config={}
    for line in (BASE/'.env').read_text().splitlines():
        if '=' in line and not line.strip().startswith('#'):
            key,value=line.split('=',1);config[key.strip()]=value.strip().strip('"').strip("'")
    config.update(os.environ)
    secret=base64.b64decode(config['JWT_SECRET'],validate=True)
    if len(secret)<32: raise ValueError('JWT_SECRET must decode to at least 32 bytes')
    def enc(value): return base64.urlsafe_b64encode(value).rstrip(b'=')
    now=int(time.time());expires=now+args.hours*3600;users={}
    for role,uid in USERS.items():
        claims={'iss':config.get('JWT_ISSUER','ubique-prayer'),'aud':[config.get('JWT_AUDIENCE','ubique-prayer')],'sub':str(uid),'iat':now,'exp':expires}
        content=enc(b'{"alg":"HS256","typ":"JWT"}')+b'.'+enc(json.dumps(claims).encode())
        token=(content+b'.'+enc(hmac.new(secret,content,hashlib.sha256).digest())).decode()
        users[role]={'userId':uid,'accessToken':token}
    local=BASE/'.local';local.mkdir(mode=0o700,exist_ok=True)
    target=local/'tokens.json'
    with os.fdopen(os.open(target,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600),'w') as out:
        json.dump({'expiresAt':expires,'users':users},out)
    target.chmod(0o600)
    print(f'Local development tokens renewed ({args.hours} hours); values not printed')
if __name__=='__main__':main()
