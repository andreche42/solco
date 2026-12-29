"""Installs an APK on an emulated phone with Google Play, with Play Protect on, and reports what it says.

It never presses "Install anyway": if Play Protect doesn't want the app, this fails.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = 'io.github.andreche42.solco'
apk, out = sys.argv[1], Path(sys.argv[2])
out.mkdir(exist_ok=True)
REFUSED = re.compile(r'harmful|unsafe|blocked|dangerous|fake app|can.t be checked|install anyway', re.I)


def adb(*command, binary=False):
    done = subprocess.run(['adb', *command], capture_output=True, timeout=120)
    return done.stdout if binary else done.stdout.decode(errors='replace')


for setting in 'package_verifier_enable', 'verifier_verify_adb_installs', 'package_verifier_user_consent':
    adb('shell', 'settings', 'put', 'global', setting, '1')
    print(setting, '=', adb('shell', 'settings', 'get', 'global', setting).strip())
print('Google Play', re.search(r'versionName=\S+', adb('shell', 'dumpsys', 'package', 'com.android.vending')).group())
time.sleep(90)  # Google Play finishes setting itself up

adb('logcat', '-c')
install = subprocess.Popen(['adb', 'install', '-r', apk], stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
said, last, refused, end = [], None, False, time.time() + 240
while time.time() < end and install.poll() is None:
    time.sleep(3)
    adb('shell', 'uiautomator', 'dump', '/sdcard/window.xml')
    try:
        nodes = list(ET.fromstring(adb('exec-out', 'cat', '/sdcard/window.xml')).iter('node'))
    except ET.ParseError:
        continue
    texts = [node.get('text') for node in nodes if node.get('text')]
    if texts != last:
        last = texts
        said.append(texts)
        print('On the screen:', texts)
        (out / f'play-protect-{len(said)}.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))
    if any(REFUSED.search(text) for text in texts):
        refused = True
        break
    for node in nodes:
        # Play Protect asks to look closer at apps it hasn't met before. That's the point.
        if re.fullmatch(r'scan app', node.get('text', ''), re.I):
            left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
            adb('shell', 'input', 'tap', str((left + right) // 2), str((top + bottom) // 2))
            break

if install.poll() is None:
    install.kill()
answer = install.stdout.read().decode(errors='replace').strip()
print('adb:', answer)
wanted = re.compile(r'verdict|VerificationCheck|APK Analysis|overallScanResult|VerifyApps|harmful|Verification package|PackageVerif', re.I)
lines = [line for line in adb('logcat', '-d').splitlines() if wanted.search(line)]
print(*(line[:500] for line in lines[-50:]), sep='\n')
installed = APP in adb('shell', 'pm', 'list', 'packages', APP)
if refused or not installed:
    sys.exit('Play Protect did not let the app in, or did not answer')
if not lines and not said:
    sys.exit('Installed, but nothing shows that Play Protect looked at it: this proves nothing')
print('Installed with Play Protect on')
