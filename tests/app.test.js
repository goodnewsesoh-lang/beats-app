// Browser test of the app screens. Run with: node tests/app.test.js  (needs Playwright + Chromium)
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const www = path.join(__dirname, '../app/src/main/assets/www');
const screens = path.join(__dirname, 'screens');
const ORIGIN = 'https://appassets.androidplatform.net';
let failures = 0;
const check = (ok, what) => { console.log((ok ? 'PASS ' : 'FAIL ') + what); if (!ok) failures++; };

function testWav() {
  const sr = 22050, n = sr, b = Buffer.alloc(44 + n * 2);
  b.write('RIFF', 0); b.writeUInt32LE(36 + n * 2, 4); b.write('WAVEfmt ', 8); b.writeUInt32LE(16, 16);
  b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22); b.writeUInt32LE(sr, 24); b.writeUInt32LE(sr * 2, 28);
  b.writeUInt16LE(2, 32); b.writeUInt16LE(16, 34); b.write('data', 36); b.writeUInt32LE(n * 2, 40);
  for (let i = 0; i < n; i++) b.writeInt16LE(Math.round(Math.sin(i * 0.1) * 12000), 44 + i * 2);
  return b;
}

async function run(label, options) {
  console.log('--- ' + label);
  const browser = await chromium.launch({ args: ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream', '--autoplay-policy=no-user-gesture-required'] });
  const context = await browser.newContext({ viewport: { width: 360, height: 740 }, deviceScaleFactor: 1, permissions: ['microphone'], hasTouch: true });
  await context.route(ORIGIN + '/**', route => {
    const file = path.join(www, new URL(route.request().url()).pathname);
    if (!fs.existsSync(file)) return route.fulfill({ status: 404, body: '' });
    const type = { '.js': 'application/javascript', '.css': 'text/css', '.html': 'text/html' }[path.extname(file)];
    route.fulfill({ body: fs.readFileSync(file), contentType: type });
  });
  await context.addInitScript(opts => {
    // Stand-in for the Android functions, remembering what was saved.
    window.saved = []; window.shared = [];
    let parts = [], name = '';
    window.BeatsNative = {
      beginFile: n => { name = n; parts = []; },
      appendFile: b => { parts.push(atob(b)); return true; },
      finishFile: () => { const data = parts.join(''); window.saved.push({ name, size: data.length, head: data.slice(0, 4) }); return 'content://test/' + window.saved.length; },
      exists: () => true,
      share: u => window.shared.push(u),
      keepAwake: () => {}
    };
    if (opts.oldPhone) Object.defineProperty(BaseAudioContext.prototype, 'audioWorklet', { get: () => undefined });
  }, options);

  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  page.on('console', m => { if (m.type() === 'error') errors.push(m.text()); });
  const ready = () => page.waitForSelector('body[data-ready="1"]');
  const ok = async () => page.click('#dlgOk');
  const tab = n => page.click(`nav button[data-view="${n}"]`);
  const shot = async n => { if (!options.oldPhone) { await page.waitForTimeout(400); await page.screenshot({ path: path.join(screens, n + '.png') }); } };

  await page.goto(ORIGIN + '/index.html');
  await ready();

  const styles = await page.evaluate(async () => {
    const out = [];
    for (const s of STYLES) {
      const p = projectFromStyle(s);
      const b = await renderSong(ctx.sampleRate, sounds, samples, p, stepSeconds(p) * 32, null);
      let peak = 0, sum = 0; const d = b.getChannelData(0);
      for (const v of d) { peak = Math.max(peak, Math.abs(v)); sum += v * v; }
      const badNote = Object.values(p.tracks).some(t => t.steps.some(v => typeof v === 'string' && !NOTES.includes(v) && !CHORDS.includes(v)));
      out.push({ name: s.name, peak, rms: Math.sqrt(sum / d.length), badNote });
    }
    return out;
  });
  for (const s of styles) check(s.rms > 0.02 && Number.isFinite(s.peak) && !s.badNote, `style ${s.name} sounds (loudness ${s.rms.toFixed(3)}, peak ${s.peak.toFixed(2)})`);

  await shot('1-studio');
  await page.click('#play');
  await page.waitForTimeout(900);
  check(await page.textContent('#nowPlaying') === 'Bar 1 of 2', 'beat plays');
  check(await page.locator('#dots i.now').count() === 1, 'position moves');
  await page.click('#play');
  check(await page.textContent('#nowPlaying') === 'Stopped', 'beat stops');

  const step = page.locator('#steps .step').nth(1);
  await step.click();
  check(await step.getAttribute('aria-pressed') === 'true', 'step turns on');
  await step.click();
  check(await step.getAttribute('aria-pressed') === 'false', 'step turns off');
  await step.click();
  await page.click('#trackChips >> text=Bass');
  await page.click('#noteChips >> text="F#"');
  await page.locator('#steps .step').nth(2).click();
  check(await page.evaluate(() => project.tracks.bass.steps[2] === 'F#'), 'note placed');

  const bpm = Number(await page.textContent('#bpm'));
  await page.click('#faster');
  check(Number(await page.textContent('#bpm')) === bpm + 1, 'speed changes by one per tap');

  await page.click('#styleChips >> text=Amapiano');
  check(await page.isVisible('#dialog'), 'asks before replacing an edited beat');
  await ok();
  check(await page.textContent('#bpm') === '112', 'style loads');

  await page.click('text=+ My style');
  await page.fill('#dlgInput', 'Fuji <b>x</b>');
  await ok();
  await page.waitForSelector('#styleChips >> text=Fuji <b>x</b>');
  check(true, 'custom style added (name shown as plain text)');

  await page.click('#saveBeat'); await page.fill('#dlgInput', 'First beat'); await ok();

  await tab('sounds');
  const chooser = page.waitForEvent('filechooser');
  await page.click('#slots >> text=Load a sound >> nth=0');
  await (await chooser).setFiles({ name: 'horn.wav', mimeType: 'audio/wav', buffer: testWav() });
  await page.waitForSelector('#slots >> text=horn · 1.0 seconds');
  await page.locator('#slots input[type=range]').nth(1).evaluate(i => { i.value = 0.5; i.dispatchEvent(new Event('input')); i.dispatchEvent(new Event('change')); });
  check(await page.evaluate(() => samples.my1.end === 0.5), 'own sound loaded and trimmed');
  await shot('4-sounds');
  const bad = page.waitForEvent('filechooser');
  await page.click('#slots >> text=Load a sound >> nth=0');
  await (await bad).setFiles({ name: 'x.mp3', mimeType: 'audio/mpeg', buffer: Buffer.from('not audio') });
  await page.waitForSelector('#toast >> text=could not be read');
  errors.length = 0;
  check(true, 'unreadable file gives a message');

  await tab('pads');
  await page.click('#capture');
  await page.click('#play');
  await page.waitForTimeout(500);
  const before = await page.evaluate(() => project.tracks.my1.steps.filter(Boolean).length);
  await page.locator('#pads .pad', { hasText: 'horn' }).click();
  const after = await page.evaluate(() => project.tracks.my1.steps.filter(Boolean).length);
  check(after === before + 1, 'pad tap is captured into the beat');
  await shot('2-pads');
  await page.click('#play');

  await page.waitForTimeout(500);   // autosave runs 0.3s after a change
  await page.reload(); await ready();
  check(await page.evaluate(() => myStyles.length === 1 && samples.my1 && samples.my1.end === 0.5 && project.tracks.my1.steps.some(Boolean)), 'work is still there after reopening');

  await tab('record');
  await page.click('#recButton');
  await page.waitForTimeout(1000);
  check((await page.textContent('#recStatus')).startsWith('Get ready'), 'count-in shown');
  await page.waitForTimeout(4500);
  check((await page.textContent('#recStatus')).startsWith('Recording'), 'recording');
  await page.click('#recButton');
  await page.waitForSelector('#takeCard:not([hidden])');
  const info = await page.evaluate(() => ({ seconds: take.seconds, have: (take.data.length - take.startSample) / ctx.sampleRate, start: take.startSample, loud: take.data.some(v => Math.abs(v) > 0.01) }));
  check(info.start > 0 && info.seconds > 2 && Math.abs(info.have - info.seconds) < 0.4 && info.loud, `voice captured and lined up (${info.seconds.toFixed(1)}s, microphone data ${info.have.toFixed(1)}s)`);
  await shot('3-record');

  const click = await page.evaluate(async () => {
    const sr = ctx.sampleRate, data = new Float32Array(sr * 2);
    data.fill(0.8, sr, sr + 100);                       // a click exactly on the first beat
    const first = async shift => {
      const b = await renderSong(sr, sounds, samples, emptyProject(), 1, { data, startSample: sr - Math.round(shift * sr), volume: 1, beatVolume: 1, shift });
      return b.getChannelData(0).findIndex(v => Math.abs(v) > 0.1) / sr;
    };
    return [await first(0), await first(0.2)];
  });
  check(click.every(t => t >= 0 && t < 0.02), 'voice timing math puts the voice on the beat ' + click.map(t => t.toFixed(3)));

  await page.click('#playTake');
  await page.waitForSelector('#busy', { state: 'hidden' });
  check(await page.textContent('#playTake') === 'Stop', 'take plays');
  await page.click('#playTake');
  await page.click('#saveTake'); await page.fill('#dlgInput', 'My: first / song?'); await ok();
  await page.waitForFunction(() => window.saved.length === 1 && document.getElementById('busy').hidden);
  const file = await page.evaluate(() => window.saved[0]);
  check(file.head === 'RIFF' && file.size > 400000 && file.name === 'My first  song.wav', `song file saved (${file.name}, ${file.size} bytes)`);
  check(await page.isHidden('#takeCard'), 'take cleared after saving');

  await tab('studio');
  await page.click('#makeSong'); await ok(); await ok();
  await page.waitForFunction(() => window.saved.length === 2 && document.getElementById('busy').hidden);
  check(true, 'song made from beat');

  await tab('library');
  await page.waitForFunction(() => document.querySelectorAll('#songList .item').length === 2);
  check(await page.locator('#beatList .item').count() === 1, 'library lists songs and beats');
  await page.locator('#songList >> text=Share').first().click();
  await page.waitForFunction(() => window.shared.length === 1);
  check(true, 'share opens');
  await page.locator('#songList >> text=Play').first().click();
  await page.waitForTimeout(400);
  check(await page.locator('#songList >> text=Stop').count() === 1, 'saved song plays');
  await shot('5-library');
  await page.locator('#songList >> text=Delete').first().click(); await ok();
  await page.waitForFunction(() => document.querySelectorAll('#songList .item').length === 1);
  check(true, 'song deleted');

  check(await page.evaluate(() => beatsBack() === true && beatsBack() === false), 'back button returns to Studio, then leaves');

  await tab('record');
  await page.click('#recButton'); await ok().catch(() => {});
  await page.waitForTimeout(800);
  await page.evaluate(() => beatsPause());
  check(await page.evaluate(() => !recorder.active && !transport.playing), 'leaving the app stops recording and sound');

  for (const view of ['studio', 'pads', 'record', 'sounds', 'library']) {
    await tab(view);
    const wide = await page.evaluate(() => document.querySelector('main').scrollWidth - document.querySelector('main').clientWidth);
    check(wide <= 0, view + ' fits a 360px screen');
  }
  await page.setViewportSize({ width: 320, height: 600 });
  await tab('studio');
  check(await page.evaluate(() => document.documentElement.scrollWidth <= 320 && document.querySelector('.tempo').getBoundingClientRect().right <= 320), 'fits a small 320px screen');
  check(errors.length === 0, 'no errors in the app ' + errors.join(' | '));
  await browser.close();
}

(async () => {
  fs.mkdirSync(screens, { recursive: true });
  await run('current phone', { oldPhone: false });
  await run('older phone (no AudioWorklet)', { oldPhone: true });
  console.log(failures ? `${failures} check(s) failed` : 'All checks passed');
  process.exit(failures ? 1 : 0);
})();
