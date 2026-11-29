#!/usr/bin/env python3
"""Fail closed if a compiled APK requests permissions outside this fork's scope."""
import argparse
import hashlib
import re
import subprocess

p = argparse.ArgumentParser()
p.add_argument('apk')
p.add_argument('--aapt', required=True)
a = p.parse_args()
permissions = subprocess.check_output([a.aapt, 'dump', 'permissions', a.apk], text=True)
actual = set(re.findall(r"uses-permission(?:-sdk-23)?: name='([^']+)'", permissions))
expected = {
    'android.permission.INTERNET', 'android.permission.ACCESS_NETWORK_STATE',
    'android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_SPECIAL_USE',
    'android.permission.POST_NOTIFICATIONS', 'android.permission.REQUEST_INSTALL_PACKAGES',
    'androidx.car.app.NAVIGATION_TEMPLATES', 'androidx.car.app.ACCESS_SURFACE',
    'com.jofin.lyricsauto.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
}
if actual != expected:
    raise SystemExit(f'Permission mismatch: unexpected={actual - expected}, missing={expected - actual}')
manifest = subprocess.check_output([a.aapt, 'dump', 'xmltree', a.apk, 'AndroidManifest.xml'], text=True)
for forbidden in ('BrowserCarService', 'UpdateJobService'):
    if forbidden in manifest:
        raise SystemExit(f'Removed component present: {forbidden}')
if 'com.jofin.lyricsauto' not in manifest:
    raise SystemExit('Wrong app identity')
print('PASS: compiled manifest matches the permission allowlist; removed components absent.')
print('\n'.join(sorted(actual)))
with open(a.apk, 'rb') as f:
    print('SHA256:', hashlib.file_digest(f, 'sha256').hexdigest())
print('This verifies manifest scope and file identity, not overall security or runtime behavior.')
