// The turntable of the app, for a page: the needle, the grooves and the flipping of discs follow the same rules.
const discs = [
  { cover: 'luce', title: 'Luce di marzo', artist: 'Viola Sarti', tracks: [['Finestre a est', 214], ['Il tram delle sette', 187], ['Luce di marzo', 326], ['Panni stesi', 158]] },
  { cover: 'night', title: 'Nightshift Radio', artist: 'The Lanterns', cd: true, tracks: [['Dial Tone', 172], ['Last Bus Home', 241], ['Vending Machine Blues', 205], ['Four A.M.', 288]] },
  { cover: 'auto', title: 'Autostrada 9', artist: 'Neon Casello', tracks: [['Casello', 95], ['Corsia di sorpasso', 252], ['Autogrill', 231], ['Tramonto a Orte', 344]] },
  { cover: 'tides', title: 'Paper Tides', artist: 'Halden', tracks: [['Low Water', 301], ['Folded Boats', 219], ['Salt Letters', 266], ['Undertow', 197]] },
  { cover: 'domenica', title: 'Domenica lenta', artist: 'Trio Ferrante', cd: true, tracks: [['Caffè', 248], ['Domenica lenta', 392], ['Il giornale', 176], ['Siesta', 324]] },
  { cover: 'garden', title: 'Static Garden', artist: 'Moth Parade', tracks: [['Seeds', 143], ['Static Garden', 238], ['Greenhouse', 210], ['Pollen', 365]] },
  { cover: 'orbit', title: 'Low Orbit', artist: 'Ada Verne', tracks: [['Countdown', 118], ['Low Orbit', 412], ['Dust Rings', 233], ['Re-entry', 257]] },
  { cover: 'stanze', title: 'Quattro stanze', artist: 'Quartetto Alba', cd: true, tracks: [['Ingresso', 262], ['Cucina', 198], ['Studio', 341], ['Terrazza', 285]] },
]
const $ = (id) => document.getElementById(id)
const still = matchMedia('(prefers-reduced-motion: reduce)').matches
const [first, last, label] = [0.95, 0.42, 0.35]
let disc = discs[0], track = 0, playing = !still, angle = 0, speed = 0, before = 0

/** Where the tracks start, from the edge (0) to the label (1): longer ones take more room. */
function grooves(tracks) {
  const total = tracks.reduce((sum, [, seconds]) => sum + seconds, 0)
  let sum = 0
  return [0, ...tracks.map(([, seconds]) => (sum += seconds) / total)]
}
const radiusAt = (place) => first + (last - first) * place

/** Degrees that put the needle at a radius. The spindle is at (0.5, 0.5) and the arm turns around (1.13, 0.17). */
function armAt(radius) {
  const [dx, dy, arm, r] = [0.5 - 1.13, 0.5 - 0.17, 0.66, radius * 0.44]
  const distance = Math.hypot(dx, dy)
  const bend = Math.acos((distance ** 2 + arm ** 2 - r ** 2) / (2 * distance * arm))
  return (Math.atan2(dy, dx) - bend) * 180 / Math.PI
}

function draw() {
  const cover = `images/covers/${disc.cover}.jpg`
  const ring = (r, width, color) => `<circle cx="500" cy="500" r="${r * 500}" fill="none" stroke="${color}" stroke-width="${width}"/>`
  const picture = (r) => `<clipPath id="c"><circle cx="500" cy="500" r="${r * 500}"/></clipPath>
    <image href="${cover}" x="${500 - r * 500}" y="${500 - r * 500}" width="${r * 1000}" height="${r * 1000}" clip-path="url(#c)"/>`
  $('face').innerHTML = `<svg viewBox="0 0 1000 1000" aria-hidden="true">` + (disc.cd
    ? `<circle cx="500" cy="500" r="500" fill="#D9DCE3"/>${picture(0.96)}
       <circle cx="500" cy="500" r="150" fill="#D9DCE3"/>${ring(0.3, 6, '#0003')}${ring(0.21, 10, '#0002')}<circle cx="500" cy="500" r="65" fill="var(--rim)"/>`
    : `<circle cx="500" cy="500" r="500" fill="#17151A"/>`
      + [...Array(47)].map((_, i) => ring(radiusAt(i / 46), 2, i % 3 ? '#ffffff0a' : '#ffffff14')).join('')
      + grooves(disc.tracks).map((place) => ring(radiusAt(place), 7, '#000') + ring(radiusAt(place), 2, '#ffffff2b')).join('')
      + picture(label) + `<circle cx="500" cy="500" r="13" fill="#E8E4DE"/>`) + '</svg>'
  $('title').textContent = disc.title
  $('artist').textContent = disc.artist
  $('tracks').innerHTML = disc.tracks.map(([name, seconds], i) =>
    `<li><button type="button"><b>${disc.cd ? '' : 'A'}${i + 1}</b>${name}<i>${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}</i></button></li>`).join('')
  ;[...$('tracks').querySelectorAll('button')].forEach((button, i) => button.onclick = () => { track = i; playing = true; update() })
}

function update() {
  const italian = document.documentElement.lang === 'it'
  $('deck').className = `deck ${disc.cd ? 'cd' : 'vinyl'}${playing ? ' playing' : ''}`
  $('arm').style.transform = `rotate(${playing ? armAt(radiusAt(grooves(disc.tracks)[track]) - 0.012) : 98}deg)`
  $('display').textContent = String(track + 1).padStart(2, '0')
  $('badge').textContent = disc.cd ? 'CD' : italian ? 'Vinile' : 'Vinyl'
  $('play').setAttribute('aria-label', playing ? (italian ? 'Ferma il disco' : 'Stop the disc') : (italian ? 'Fai girare il disco' : 'Spin the disc'))
  ;[...$('tracks').querySelectorAll('button')].forEach((button, i) => button.setAttribute('aria-pressed', i === track))
  ;[...$('crate').children].forEach((button, i) => button.setAttribute('aria-pressed', discs[i] === disc))
  document.querySelectorAll('[data-shot]').forEach((image) => {
    image.src = `images/${document.documentElement.lang}/${image.dataset.shot}.webp`
    image.alt = {
      'scan-added': italian ? 'Solco ha appena riconosciuto e aggiunto un vinile' : 'Solco has just recognized and added a vinyl',
      vinyl: italian ? 'La pagina di un vinile, con giradischi e tracce' : 'The page of a vinyl, with turntable and tracks',
      home: italian ? 'La collezione, con i dischi che spuntano dalle copertine' : 'The collection, with discs peeking out of their sleeves',
    }[image.dataset.shot]
  })
}

function put(next) {
  if (next === disc) return
  disc = next
  track = 0
  playing = false
  $('disc').classList.add('away')
  update()
  setTimeout(() => {
    if (disc !== next) return
    draw()
    $('disc').classList.remove('away')
    playing = true
    update()
  }, still ? 0 : 450)
}

$('crate').innerHTML = discs.map(({ cover, title, artist, cd }) =>
  `<button type="button" aria-label="${title}, ${artist}, ${cd ? 'CD' : 'LP'}"><img src="images/covers/${cover}.jpg" alt="" width="500" height="500"></button>`).join('')
;[...$('crate').children].forEach((button, i) => button.onclick = () => put(discs[i]))
$('play').onclick = () => { playing = !playing; update() }
$('language').onclick = () => {
  const language = document.documentElement.lang === 'it' ? 'en' : 'it'
  document.documentElement.lang = document.documentElement.dataset.lang = language
  try { localStorage.setItem('language', language) } catch {}
  update()
}

requestAnimationFrame(function turn(now) {
  const seconds = Math.min((now - before) / 1000, 0.1)
  before = now
  const full = disc.cd ? 420 : 200 // a record makes 33 turns a minute
  const target = playing && !still ? full : 0
  const step = full * seconds / 1.1
  speed = speed < target ? Math.min(speed + step, target) : Math.max(speed - step, target)
  if (speed) $('face').style.transform = `rotate(${angle = (angle + speed * seconds) % 360}deg)`
  requestAnimationFrame(turn)
})
draw()
update()
