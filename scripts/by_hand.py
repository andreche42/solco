"""Writes a disc no archive has on an emulated phone, with pictures of its cover from the camera app and from the gallery."""
import sys
import time

from device import adb, find, own_log, shoot, show, start, tap

start()
find('Frame the barcode on the back')
adb('push', 'app/src/test/resources/covers/luce.jpg', '/sdcard/Pictures/luce.jpg')
adb('shell', 'content', 'call', '--uri', 'content://media', '--method', 'scan_volume', '--arg', 'external_primary')
tap('Type the code')
find('Look up')
adb('shell', 'input', 'text', '2999999999991')  # a code for shops' own use: no album will ever have it
tap('Look up')
tap('Enter it by hand', 240)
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
