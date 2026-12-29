// Turns the screens drawn by ScreensTest into the pictures of the README and the website.
//   ./gradlew testDebugUnitTest -Pshots --tests '*ScreensTest'
//   node scripts/pictures.js        (needs Playwright, and Pillow for the animation)
const { chromium } = require('playwright')
const fs = require('fs')
const path = require('path')
const { execFileSync } = require('child_process')

const root = path.join(__dirname, '..')
const shots = path.join(root, 'app/build/shots')
const out = path.join(root, 'docs/images')
const data = (file, type) => `data:${type};base64,${fs.readFileSync(file).toString('base64')}`
const font = data(path.join(root, 'docs/fonts/outfit.woff2'), 'font/woff2')
// Without its tile, which would vanish into the background.
const logo = `data:image/svg+xml;base64,${Buffer.from(
  fs.readFileSync(path.join(out, 'logo.svg'), 'utf8').replace(/<rect.*\n/, '').replace('0 0 256 256', '32 32 192 192')).toString('base64')}`
const texts = {
  it: { claim: 'La tua collezione di vinili e CD,<br>un codice a barre alla volta.' },
  en: { claim: 'Your vinyls and CDs,<br>one barcode at a time.' },
}
const css = `
  @font-face { font-family: Outfit; src: url(${font}); font-weight: 100 900 }
  * { box-sizing: border-box } body { margin: 0; font-family: Outfit; color: #2B1712 }
  .phone { background: #1c1311; padding: 11px; border-radius: 54px; display: block }
  .phone img { display: block; width: 100%; border-radius: 43px }`
const shot = (language, name) => {
  const own = path.join(shots, language === 'en' ? 'en' : '', `${name}.png`)
  return data(fs.existsSync(own) ? own : path.join(shots, `${name}.png`), 'image/png')
}

async function main() {
  const browser = await chromium.launch()
  const page = await browser.newPage({ deviceScaleFactor: 2 })
  const draw = async (html, file, width, height) => {
    await page.setViewportSize({ width, height })
    await page.setContent(`<style>${css}</style>${html}`)
    await page.evaluate(() => Promise.all([document.fonts.ready, ...[...document.images].map((i) => i.decode())]))
    const png = await page.screenshot({ omitBackground: true, clip: { x: 0, y: 0, width, height } })
    execFileSync('python3', ['-I', '-c',
      'import sys,io;from PIL import Image;Image.open(io.BytesIO(sys.stdin.buffer.read())).save(sys.argv[1],"WEBP",quality=88,method=6)', file],
      { input: png })
  }
  for (const language of ['it', 'en']) {
    fs.mkdirSync(path.join(out, language), { recursive: true })
    for (const name of ['home', 'scan-added', 'vinyl', 'cd', 'vinyl-dark']) {
      if (language === 'en' && !fs.existsSync(path.join(shots, 'en', `${name}.png`))) continue
      await draw(`<div class="phone" style="width:360px"><img src="${shot(language, name)}"></div>`,
        path.join(out, language, `${name}.webp`), 360, 755)
    }
    const grooves = [...Array(16)].map((_, i) =>
      `<circle cx="1010" cy="640" r="${170 + i * 62}" fill="none" stroke="#C4633A" stroke-opacity=".16" stroke-width="2"/>`).join('')
    await draw(`
      <div style="position:relative;width:1280px;height:640px;overflow:hidden;border-radius:44px;background:linear-gradient(120deg,#FFE9E1,#FFC9B5)">
        <svg width="1280" height="640" style="position:absolute">${grooves}</svg>
        <div style="position:absolute;left:72px;top:172px">
          <div style="display:flex;align-items:center;gap:22px"><img src="${logo}" width="92"><span style="font-size:92px;font-weight:700;letter-spacing:-2px">Solco</span></div>
          <div style="font-size:33px;line-height:1.28;margin-top:26px;color:#5B2E1E;font-weight:500">${texts[language].claim}</div>
        </div>
        ${[['scan-added', 582, 124, -5], ['home', 948, 124, 5], ['vinyl', 765, 56, 0]].map(([name, x, y, turn]) => `
          <div class="phone" style="position:absolute;left:${x}px;top:${y}px;width:290px;transform:rotate(${turn}deg);box-shadow:0 24px 60px #5b1b0055;border-radius:46px;padding:9px"><img style="border-radius:37px" src="${shot(language, name)}"></div>`).join('')}
      </div>`, path.join(out, language, 'hero.webp'), 1280, 640)
  }
  await browser.close()
  execFileSync('python3', ['-I', '-c', `
import sys, glob
from PIL import Image
frames = [Image.open(f).convert('RGB') for f in sorted(glob.glob(sys.argv[1] + '/*.png'))]
frames = [f.resize((720, round(720 * f.height / f.width)), Image.LANCZOS) for f in frames]
frames[0].save(sys.argv[2], save_all=True, append_images=frames[1:], duration=32, loop=0, quality=72, method=4)
`, path.join(shots, 'turn'), path.join(out, 'turntable.webp')])
}
main()
