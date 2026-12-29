"""Uses the release APK on an emulated phone like an owner would, against the real MusicBrainz."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APP = 'io.github.andreche42.solco'
apk, out = sys.argv[1], Path(sys.argv[2])
out.mkdir(exist_ok=True)


def adb(*command, binary=False):
    done = subprocess.run(['adb', *command], capture_output=True, timeout=120)
    return done.stdout if binary else done.stdout.decode(errors='replace')


def shoot(name):
    (out / f'{name}.png').write_bytes(adb('exec-out', 'screencap', '-p', binary=True))


def nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/window.xml')
    try:
        return list(ET.fromstring(adb('exec-out', 'cat', '/sdcard/window.xml')).iter('node'))
    except ET.ParseError:
        return []


def find(text, seconds=20):
    """The middle of what says one of the texts. MusicBrainz can take a while, so it waits."""
    wanted = re.compile(text)
    end = time.time() + seconds
    while time.time() < end:
        for node in nodes():
            if wanted.fullmatch(node.get('text', '')) or wanted.fullmatch(node.get('content-desc', '')):
                left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
                return (left + right) // 2, (top + bottom) // 2
        time.sleep(1)
    shoot('failed')
    print(adb('logcat', '-d', '-t', '200', '*:W'))
    sys.exit(f'Not on the screen: {text}')


def tap(text, seconds=20):
    x, y = find(text, seconds)
    adb('shell', 'input', 'tap', str(x), str(y))
    time.sleep(1)


def look_up(code, answer):
    tap('Type the code')
    find('Look up')
    adb('shell', 'input', 'text', code)
    tap('Look up')
    find(answer, 60)
    print(code, '->', answer)


print(adb('install', '-r', apk))
adb('logcat', '-c')
adb('shell', 'am', 'start', '-W', '-n', f'{APP}/.MainActivity')
find('Your collection', 60)
time.sleep(2)
shoot('1-empty')

tap('Scan')
find('Solco needs the camera')
adb('shell', 'pm', 'grant', APP, 'android.permission.CAMERA')
adb('shell', 'am', 'start', '-n', f'{APP}/.MainActivity')
time.sleep(4)
shoot('2-camera')

look_up('888837168618', 'Vinyl added')
time.sleep(4)
shoot('3-vinyl-added')
look_up('888837168625', 'CD added')
look_up('888837168618', 'You already have this vinyl')

tap('Open')
find('Side A')
find('Give Life Back to Music')
time.sleep(4)
shoot('4-vinyl')
tap('Side B')
time.sleep(3)
shoot('5-side-b')
tap('Back')
find('2 discs')
time.sleep(2)
shoot('6-home')

tap('Search by name')
find('Album or artist')
adb('shell', 'input', 'text', 'battiato%svoce%spadrone')
tap('La voce del padrone', 60)
find('This edition|Side A|Tracks|1|A1', 60)
time.sleep(4)
shoot('7-by-name')

# Without a connection, and after a restart, everything is still there.
adb('shell', 'svc', 'wifi', 'disable')
adb('shell', 'svc', 'data', 'disable')
adb('shell', 'am', 'force-stop', APP)
adb('shell', 'am', 'start', '-W', '-n', f'{APP}/.MainActivity')
find('3 discs', 30)
time.sleep(3)
shoot('8-offline')

tap('La voce del padrone')
tap('More')
tap('Remove from collection')
find('2 discs')
tap('Undo')
find('3 discs')

log = adb('logcat', '-d')
if 'FATAL EXCEPTION' in log:
    sys.exit(log[log.index('FATAL EXCEPTION') - 200:][:4000])
print('All good')
