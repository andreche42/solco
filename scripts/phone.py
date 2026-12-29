"""Uses the release APK on an emulated phone like an owner would, against the real MusicBrainz."""
import sys
import time

from device import APP, adb, find, own_log, shoot, start, tap


def look_up(code, answer):
    tap('Type the code')
    find('Look up')
    adb('shell', 'input', 'text', code)
    tap('Look up')
    find(answer, 240)
    print(code, '->', answer)


start()
find('Frame the barcode on the back')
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
tap('La voce del padrone', 240)
find('This edition|Side A|Tracks|1|A1', 240)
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

if 'FATAL EXCEPTION' in own_log():
    sys.exit(own_log())
print('All good')
