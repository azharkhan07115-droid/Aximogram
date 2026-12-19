#!/usr/bin/env python3
import os,re

def valid(app_id,app_hash):
    return bool(re.fullmatch(r"[1-9][0-9]{0,9}",app_id)) and int(app_id)<=2147483647 and app_id not in ('4','6') and bool(re.fullmatch(r"[a-fA-F0-9]{32}",app_hash))

if __name__ == '__main__':
    if not valid(os.environ.get('TELEGRAM_APP_ID','').strip(),os.environ.get('TELEGRAM_APP_HASH','').strip()):
        raise SystemExit('Add valid owner credentials as repository Actions secrets: TELEGRAM_APP_ID and TELEGRAM_APP_HASH. Sample defaults are disabled.')
    print('Required Telegram build credentials are configured; values are not logged.')
