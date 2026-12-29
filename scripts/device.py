"""An emulated phone, used by looking at its screen and tapping. The APK and the folder for pictures come from the command line."""
import base64
import re
import shutil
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


def show(name):
    """A small copy of a picture in the log, for whoever can read the log but can't download the pictures."""
    if shutil.which('ffmpeg'):
        small = ['ffmpeg', '-loglevel', 'error', '-i', out / f'{name}.png', '-vf', 'scale=360:-1', '-q:v', '8', '-f', 'mjpeg', '-']
        print(f'PICTURE {name}', base64.b64encode(subprocess.run(small, capture_output=True).stdout).decode())


def nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/window.xml')
    try:
        return list(ET.fromstring(adb('exec-out', 'cat', '/sdcard/window.xml')).iter('node'))
    except ET.ParseError:
        return []


def middle(node):
    left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
    return (left + right) // 2, (top + bottom) // 2


def find(text, seconds=20):
    """The middle of what says one of the texts, once it's there."""
    wanted = re.compile(text)
    end = time.time() + seconds
    while time.time() < end:
        for node in nodes():
            if node.get('text') == 'Wait':  # that complaint, from before it was turned off
                adb('shell', 'input', 'tap', *map(str, middle(node)))
            # MusicBrainz turns many requests away, above all from shared addresses like a runner's.
            elif node.get('text') == 'Try again' and text != 'Try again':
                print('MusicBrainz is busy, trying again')
                adb('shell', 'input', 'tap', *map(str, middle(node)))
            elif wanted.fullmatch(node.get('text', '')) or wanted.fullmatch(node.get('content-desc', '')):
                return middle(node)
        time.sleep(1)
    shoot('failed')
    show('failed')
    print('On the screen:', [node.get('text') or node.get('content-desc') for node in nodes()])
    print('In front:', *re.findall(r'(?:topResumedActivity|mCurrentFocus)=.*', adb('shell', 'dumpsys', 'activity', 'activities') + adb('shell', 'dumpsys', 'window')))
    print(own_log()[-9000:])
    sys.exit(f'Not on the screen: {text}')


def own_log():
    lines = adb('logcat', '-d').splitlines()
    return '\n'.join(line for line in lines if re.search(r' [EW] AndroidRuntime|Solco|ANR in|CameraX|barhopper|MLKit|BarcodeScanner', line))


def tap(text, seconds=20):
    x, y = find(text, seconds)
    adb('shell', 'input', 'tap', str(x), str(y))
    time.sleep(1)


def start():
    """Installs the app, opens it and goes to the camera, answering Android's question about it."""
    print(adb('install', '-r', apk))
    # The launcher of a slow emulator often hangs, and Android's complaint about it takes what is being typed.
    adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
    adb('logcat', '-c')
    print(adb('shell', 'am', 'start', '-W', '-n', f'{APP}/.MainActivity'))
    find('Your collection', 120)  # a phone that has just started is slow
    time.sleep(2)
    shoot('1-empty')
    tap('Scan')
    tap('Allow the camera')
    tap('While using the app')
