"""Uses the release APK on an emulated phone like an owner would, against the real MusicBrainz."""
import sys
import time

from device import APP, adb, find, nodes, own_log, shoot, show, start, tap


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

# A preview really plays: Android says that a player of ours has started, and it ends by itself after half a minute.
tap('Give Life Back to Music')
find('Stop the preview', 60)
playing = [line for line in adb('shell', 'dumpsys', 'audio').splitlines() if 'state:started' in line and 'USAGE_MEDIA' in line]
print(*playing, sep='\n')
assert playing, 'Silence'
time.sleep(8)
shoot('4-preview')
show('4-preview')
find('Preview provided courtesy of iTunes')
find('Side A')
end = time.time() + 60
while any(node.get('content-desc') == 'Stop the preview' for node in nodes()):
    assert time.time() < end, 'The preview never ends'
    time.sleep(2)
tap('The Game of Love')
find('Stop the preview', 60)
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

# Out to a file and back in: only the disc that was removed is added.
tap('Settings')
tap('Export')
tap('SAVE|Save', 40)
find('3 discs exported.')
tap('Back')
tap('La voce del padrone')
tap('More')
tap('Remove from collection')
find('2 discs')
tap('Settings')
tap('Import')
time.sleep(3)
shoot('9-files')
tap(r'solco-.*\.json', 40)
find(r'1 disc added\. You already had 2\.')
shoot('10-imported')
show('10-imported')
tap('Back')
find('3 discs')

# A disc no archive has, with pictures of its cover: one from the camera app, then one from the gallery.
adb('push', 'app/src/test/resources/covers/luce.jpg', '/sdcard/Pictures/luce.jpg')
adb('shell', 'content', 'call', '--uri', 'content://media', '--method', 'scan_volume', '--arg', 'external_primary')
tap('Search by name')
tap('Enter it by hand', 40)
tap('Take a photo')
tap('Shutter|Take photo', 60)
tap('Done|OK', 40)
tap('Use it', 40)
find('Remove the photo')
tap('From the gallery')
time.sleep(3)
shoot('11-gallery')
tap('Photo taken.*|Media item.*', 40)
find('Use it', 40)
shoot('12-crop')
tap('Use it')
tap('Title')
adb('shell', 'input', 'text', 'Luce%sdi%smarzo')
adb('shell', 'input', 'keyevent', 'KEYCODE_ESCAPE')
time.sleep(1)
tap('Add a track')
adb('shell', 'input', 'text', 'Finestre')
time.sleep(1)
shoot('13-by-hand')
show('13-by-hand')
tap('Add')
find('Finestre')
time.sleep(3)
shoot('14-own-disc')
show('14-own-disc')

if 'FATAL EXCEPTION' in own_log():
    sys.exit(own_log())
print('All good')
