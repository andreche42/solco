"""Holds barcodes in front of an emulated phone's camera and checks that the app reads them by itself.

First "camera.py video <file>" films them: that's the video the emulator is to show as its camera, over and over.
Then "camera.py <apk> <folder>" uses the app. The two codes are of one album, on vinyl and on CD: only they tell which is which.
"""
import subprocess
import sys

VINYL, CD = '0888837168618', '0888837168625'
L = '0001101 0011001 0010011 0111101 0100011 0110001 0101111 0111011 0110111 0001011'.split()
R = [''.join('10'[int(bit)] for bit in digit) for digit in L]
G = [digit[::-1] for digit in R]
FIRST = 'LLLLLL LLGLGG LLGGLG LLGGGL LGLLGG LGGLLG LGGGLL LGLGLG LGLGGL LGGLGL'.split()


def ean13(code):
    digits = [int(digit) for digit in code]
    left = ''.join((L if side == 'L' else G)[digit] for side, digit in zip(FIRST[digits[0]], digits[1:7]))
    return '101' + left + '01010' + ''.join(R[digit] for digit in digits[7:]) + '101'


def picture(code, path, width=1280, height=720, bar=2):
    """A white label with the barcode, on grey, as a PGM. Without a code, only the grey.

    An upright phone sees only a strip of the video, from about 260 to 595 pixels from the left: the label is there.
    """
    bars = ean13(code) if code else ''
    label = (len(bars) + 24) * bar if code else 0
    x0, y0 = 428 - label // 2, 200
    grey = bytes([110]) * width
    side = bytes([110]) * x0
    quiet = bytes([245]) * (12 * bar)
    inside = b''.join(bytes([15 if bit == '1' else 245]) * bar for bit in bars)
    line = (side + quiet + inside + quiet).ljust(width, bytes([110])) if code else grey
    blank = (side + bytes([245]) * label).ljust(width, bytes([110]))
    rows = [line if y0 + 30 <= y < y0 + 290 else blank if y0 <= y < y0 + 320 else grey for y in range(height)]
    with open(path, 'wb') as file:
        file.write(b'P5 %d %d 255\n' % (width, height) + b''.join(rows))


def film(path):
    """Each code for a while, with nothing in between for long enough to look it up."""
    scenes = [(None, 10), (VINYL, 8), (None, 14), (CD, 8), (None, 4)]
    command = ['ffmpeg', '-y', '-loglevel', 'error']
    for number, (code, seconds) in enumerate(scenes):
        picture(code, f'/tmp/scene{number}.pgm')
        command += ['-loop', '1', '-framerate', '15', '-t', str(seconds), '-i', f'/tmp/scene{number}.pgm']
    command += ['-filter_complex', f'concat=n={len(scenes)}', '-pix_fmt', 'yuv420p', path]
    subprocess.run(command, check=True)


def scan():
    from device import find, own_log, shoot, show, start, tap
    start()
    find('Frame the barcode on the back')
    for name, answer in ('vinyl', 'Vinyl added|You already have this vinyl'), ('cd', 'CD added|You already have this CD'):
        find(answer, 240)
        shoot(name)
        show(name)
        print('Read and recognised:', name)
    tap('Back')
    find('2 discs')
    shoot('home')
    show('home')
    if 'FATAL EXCEPTION' in own_log():
        sys.exit(own_log())
    print('All good')


if sys.argv[1] == 'video':
    film(sys.argv[2])
else:
    scan()
