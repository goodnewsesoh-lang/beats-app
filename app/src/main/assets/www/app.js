/* Beats app: screens, playback, recording and the library. */
'use strict';

const MAX_RECORD_SECONDS = 240;
const MAX_SOUND_BYTES = 15 * 1024 * 1024;

const $ = id => document.getElementById(id);
const el = (tag, cls, text) => {
  const e = document.createElement(tag);
  if (cls) e.className = cls;
  if (text !== undefined) e.textContent = text;
  return e;
};
const button = (cls, text, onClick) => {
  const b = el('button', cls, text);
  b.addEventListener('click', onClick);
  return b;
};
const clock = s => Math.floor(s / 60) + ':' + String(Math.floor(s % 60)).padStart(2, '0');
const clone = o => JSON.parse(JSON.stringify(o));
const newId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);

/* ---------- Storage on the phone ---------- */
const db = (() => {
  let handle;
  const open = () => handle || (handle = new Promise((resolve, reject) => {
    const req = indexedDB.open('beats', 1);
    req.onupgradeneeded = () => ['kv', 'sounds', 'beats', 'songs'].forEach(s => req.result.createObjectStore(s));
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  }));
  const run = async (store, mode, fn) => {
    const d = await open();
    return new Promise((resolve, reject) => {
      const tx = d.transaction(store, mode);
      const req = fn(tx.objectStore(store));
      tx.oncomplete = () => resolve(req.result);
      tx.onerror = tx.onabort = () => reject(tx.error);
    });
  };
  return {
    get: (s, k) => run(s, 'readonly', o => o.get(k)),
    all: s => run(s, 'readonly', o => o.getAll()),
    put: (s, k, v) => run(s, 'readwrite', o => o.put(v, k)),
    del: (s, k) => run(s, 'readwrite', o => o.delete(k))
  };
})();

/* ---------- State ---------- */
let project = projectFromStyle(STYLES[0]);
let myStyles = [];
let selected = 'kick';
let bar = 0;
let padNotes = { note: 'A', chord: 'Am' };
let noteFor = { log: 'A', bass: 'A', keys: 'Am' };
let capture = false;
let dirty = false;            // true once the user changes a beat

let ctx, master, sounds;
const samples = {};           // user's own sounds, by slot id
const live = new Set();       // sources currently scheduled, so Stop can silence them

const transport = { playing: false, timer: 0, step: 0, nextTime: 0, queue: [], shown: -1 };

function audio() {
  if (!ctx) {
    const AC = window.AudioContext || window.webkitAudioContext;
    ctx = new AC({ latencyHint: 'interactive' });
    master = makeMaster(ctx);
    sounds = makeBuiltInSounds(ctx);
  }
  if (ctx.state === 'suspended') ctx.resume();
  return ctx;
}

let saveTimer = 0;
function changed() {
  dirty = true;
  clearTimeout(saveTimer);
  saveTimer = setTimeout(persist, 300);
}
function persist() {
  db.put('kv', 'current', { project, dirty }).catch(() => toast('Could not save. Phone storage may be full.'));
}

/* ---------- Messages and dialogs ---------- */
let toastTimer = 0;
function toast(message) {
  $('toast').textContent = message;
  $('toast').classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => $('toast').classList.remove('show'), 3500);
}

let dialogDone = null;
function dialog({ title, text = '', input = null, choices = null, ok = 'OK' }) {
  if (dialogDone) dialogDone(null);
  $('dlgTitle').textContent = title;
  $('dlgText').textContent = text;
  $('dlgText').hidden = !text;
  $('dlgInput').hidden = input === null;
  $('dlgInput').value = input || '';
  let choice = choices ? choices[0].value : true;
  $('dlgChoices').replaceChildren();
  (choices || []).forEach((c, i) => {
    const b = button('ghost' + (i === 0 ? ' on' : ''), c.label, () => {
      choice = c.value;
      [...$('dlgChoices').children].forEach(x => x.classList.toggle('on', x === b));
    });
    $('dlgChoices').appendChild(b);
  });
  $('dlgOk').textContent = ok;
  $('dialog').hidden = false;
  return new Promise(resolve => {
    dialogDone = accepted => {
      dialogDone = null;
      $('dialog').hidden = true;
      $('dlgInput').blur();
      if (!accepted) return resolve(null);
      resolve(input === null ? choice : ($('dlgInput').value.trim() || input));
    };
  });
}
$('dlgOk').addEventListener('click', () => dialogDone && dialogDone(true));
$('dlgCancel').addEventListener('click', () => dialogDone && dialogDone(false));

function busy(message) {
  $('busyText').textContent = message || '';
  $('busy').hidden = !message;
}
const nextFrame = () => new Promise(r => setTimeout(r, 40));

/* ---------- Playback ---------- */
function startTransport(when) {
  audio();
  stopPreview();
  transport.playing = true;
  transport.step = 0;
  transport.nextTime = when || ctx.currentTime + 0.08;
  transport.queue = [];
  transport.timer = setInterval(tick, 25);
  tick();
  $('play').classList.add('on');
  $('play').setAttribute('aria-label', 'Stop');
  $('nowPlaying').textContent = 'Playing';
  requestAnimationFrame(draw);
}
function tick() {
  while (transport.nextTime < ctx.currentTime + 0.15) {
    scheduleStep(ctx, master, sounds, samples, project, transport.step, transport.nextTime, live);
    transport.queue.push({ step: transport.step, time: transport.nextTime });
    transport.nextTime += stepSeconds(project);
    transport.step = (transport.step + 1) % STEPS;
  }
}
function stopTransport() {
  clearInterval(transport.timer);
  transport.playing = false;
  transport.queue = [];
  live.forEach(s => { try { s.stop(); } catch (e) { /* already stopped */ } });
  live.clear();
  $('play').classList.remove('on');
  $('play').setAttribute('aria-label', 'Play');
  $('nowPlaying').textContent = 'Stopped';
  showStep(-1);
}
function draw() {
  if (!transport.playing) return;
  let current = null;
  while (transport.queue.length && transport.queue[0].time <= ctx.currentTime) current = transport.queue.shift();
  if (current) showStep(current.step);
  requestAnimationFrame(draw);
}
function showStep(step) {
  transport.shown = step;
  const inBar = step < 0 ? -1 : step % 16;
  const playingBar = step < 0 ? -1 : Math.floor(step / 16);
  [...$('dots').children].forEach((d, i) => d.classList.toggle('now', i === inBar));
  [...$('steps').children].forEach((d, i) => d.classList.toggle('now', playingBar === bar && i === inBar));
  [...$('barSeg').children].forEach((b, i) => b.classList.toggle('playing', i === playingBar));
  document.querySelectorAll('.cells').forEach(c =>
    [...c.children].forEach((d, i) => d.classList.toggle('now', playingBar === bar && i === inBar)));
  if (step >= 0 && !recorder.active) $('nowPlaying').textContent = 'Bar ' + (playingBar + 1) + ' of 2';
}

function preview(trackId, value) {
  audio();
  playHit(ctx, master, sounds, samples, trackId, value, ctx.currentTime + 0.005, project.tracks[trackId].vol, null);
}

/* ---------- Studio screen ---------- */
const trackInfo = id => TRACKS.find(t => t.id === id);
const trackLabel = t => (t.type === 'sample' && samples[t.id]) ? samples[t.id].name : t.name;
const needsNote = t => t.type === 'note' || t.type === 'chord';

function renderStyles() {
  const box = $('styleChips');
  box.replaceChildren();
  STYLES.concat(myStyles).forEach(s => {
    box.appendChild(button('chip' + (project.style === s.name ? ' on' : ''), s.name, () => chooseStyle(s)));
  });
  box.appendChild(button('chip add', '+ My style', addStyle));
  $('styleLabel').textContent = project.style;
}

async function chooseStyle(style) {
  if (recorder.active) return toast('Stop recording first.');
  if (dirty) {
    const ok = await dialog({ title: 'Load ' + style.name + '?', text: 'This replaces the beat on screen. Save it first if you want to keep it.', ok: 'Load' });
    if (!ok) return;
  }
  project = style.project ? clone(style.project) : projectFromStyle(style);
  project.style = style.name;
  dirty = false;
  persist();
  renderAll();
}

async function addStyle() {
  const name = await dialog({ title: 'Add your own style', text: 'Type any music style. The beat on screen becomes its starting pattern.', input: '', ok: 'Add' });
  if (name === null) return;
  if (!name) return toast('Type a name for the style.');
  if (STYLES.concat(myStyles).some(s => s.name.toLowerCase() === name.toLowerCase())) return toast('You already have that style.');
  project.style = name;
  myStyles.push({ name, project: clone(project) });
  await db.put('kv', 'styles', myStyles);
  dirty = false;
  persist();
  renderAll();
  toast(name + ' added to your styles.');
}

function renderTrackChips() {
  const box = $('trackChips');
  box.replaceChildren();
  TRACKS.forEach(t => box.appendChild(button('chip' + (selected === t.id ? ' on' : ''), trackLabel(t), () => selectTrack(t.id, true))));
}

function selectTrack(id, sound) {
  selected = id;
  renderTrack();
  renderTrackChips();
  renderOverview();
  if (sound) {
    const chip = $('trackChips').children[TRACKS.findIndex(t => t.id === id)];
    chip.scrollIntoView({ block: 'nearest', inline: 'center' });
    preview(id, needsNote(trackInfo(id)) ? noteFor[id] : 1);
  }
}

function renderTrack() {
  const t = trackInfo(selected), tr = project.tracks[selected];
  $('trackName').textContent = trackLabel(t);
  const noteBox = $('noteChips');
  noteBox.hidden = !needsNote(t);
  noteBox.replaceChildren();
  if (needsNote(t)) {
    (t.type === 'chord' ? CHORDS : NOTES).forEach(n => noteBox.appendChild(
      button('chip' + (noteFor[t.id] === n ? ' on' : ''), n, () => { noteFor[t.id] = n; preview(t.id, n); renderTrack(); })));
  }
  let hint = '';
  if (needsNote(t)) hint = 'Pick a ' + (t.type === 'chord' ? 'chord' : 'note') + ', then tap the boxes. Tap again to remove it.';
  if (t.type === 'sample' && !samples[t.id]) hint = 'No sound here yet. Add one on the Sounds screen.';
  $('trackHint').textContent = hint;
  $('trackHint').hidden = !hint;
  const grid = $('steps');
  const scroll = noteBox.dataset.track === t.id ? noteBox.scrollLeft : 0;
  grid.replaceChildren();
  for (let i = 0; i < 16; i++) {
    const index = bar * 16 + i, value = tr.steps[index];
    const on = value !== null;
    const b = button('step' + (i % 4 === 0 ? ' beat' : '') + (on ? ' on' : ''), on && needsNote(t) ? String(value) : '', () => toggleStep(index));
    b.style.setProperty('--c', t.color);
    b.setAttribute('aria-pressed', on);
    b.setAttribute('aria-label', 'Step ' + (i + 1));
    b.appendChild(el('small', '', String(i + 1)));
    grid.appendChild(b);
  }
  noteBox.dataset.track = t.id;
  noteBox.scrollLeft = scroll;
  $('trackVol').value = Math.round(tr.vol * 100);
  $('muteTrack').classList.toggle('on', tr.mute);
  $('muteTrack').textContent = tr.mute ? 'Muted' : 'Mute';
  [...$('barSeg').children].forEach((b, i) => b.classList.toggle('on', i === bar));
  if (transport.playing) showStep(transport.shown);
}

function toggleStep(index) {
  const t = trackInfo(selected), steps = project.tracks[selected].steps;
  const value = needsNote(t) ? noteFor[t.id] : 1;
  // Tapping a box that holds a different note changes the note instead of removing it.
  steps[index] = steps[index] === value ? null : value;
  if (steps[index] !== null && !transport.playing) preview(selected, value);
  changed();
  renderTrack();
  renderOverview();
}

function renderOverview() {
  const box = $('overview');
  box.replaceChildren();
  TRACKS.forEach(t => {
    const tr = project.tracks[t.id];
    const used = tr.steps.some(v => v !== null);
    if (!used && t.id !== selected) return;
    const lane = button('lane' + (t.id === selected ? ' on' : '') + (tr.mute ? ' muted' : ''), undefined, () => selectTrack(t.id, false));
    lane.appendChild(el('b', '', trackLabel(t)));
    const cells = el('span', 'cells');
    for (let i = 0; i < 16; i++) cells.appendChild(el('i', tr.steps[bar * 16 + i] !== null ? 'on' : ''));
    cells.style.setProperty('--c', t.color);
    lane.appendChild(cells);
    box.appendChild(lane);
  });
}

function renderTempo() {
  $('bpm').textContent = project.bpm;
  $('swing').value = Math.round(project.swing * 100);
  $('swingOut').textContent = Math.round(project.swing * 100) + '%';
}
function changeTempo(by) {
  if (recorder.active) return toast('Speed is locked while recording.');
  project.bpm = Math.max(60, Math.min(180, project.bpm + by));
  changed();
  renderTempo();
}
function holdRepeat(node, fn) {
  let wait, repeat;
  const end = () => { clearTimeout(wait); clearInterval(repeat); };
  node.addEventListener('pointerdown', () => { end(); fn(); wait = setTimeout(() => { repeat = setInterval(fn, 80); }, 450); });
  ['pointerup', 'pointerleave', 'pointercancel'].forEach(n => node.addEventListener(n, end));
  node.addEventListener('click', e => { if (e.detail === 0) fn(); });   // keyboard
  node.addEventListener('contextmenu', e => e.preventDefault());
}

/* ---------- Pads screen ---------- */
function renderPads() {
  const notes = $('padNotes');
  const scroll = notes.scrollLeft;
  notes.replaceChildren();
  NOTES.forEach(n => notes.appendChild(button('chip' + (padNotes.note === n ? ' on' : ''), n, () => {
    padNotes.note = n;
    padNotes.chord = CHORDS.includes(padNotes.chord) ? padNotes.chord : 'Am';
    renderPads();
  })));
  CHORDS.forEach(n => notes.appendChild(button('chip' + (padNotes.chord === n ? ' on' : ''), n + ' chord', () => {
    padNotes.chord = n;
    renderPads();
  })));
  notes.scrollLeft = scroll;
  const box = $('pads');
  box.replaceChildren();
  TRACKS.forEach(t => {
    const empty = t.type === 'sample' && !samples[t.id];
    const value = t.type === 'note' ? padNotes.note : t.type === 'chord' ? padNotes.chord : 1;
    const label = trackLabel(t) + (needsNote(t) ? ' ' + value : '');
    const pad = el('button', 'pad' + (empty ? ' empty' : ''), label);
    pad.style.setProperty('--c', t.color);
    const hit = () => {
      if (empty) return showView('sounds');
      preview(t.id, value);
      pad.classList.add('hit');
      setTimeout(() => pad.classList.remove('hit'), 110);
      if (capture && transport.playing) captureHit(t.id, value);
    };
    pad.addEventListener('pointerdown', e => { e.preventDefault(); hit(); });
    pad.addEventListener('click', e => { if (e.detail === 0) hit(); });
    box.appendChild(pad);
  });
}

/* Put a tap on the nearest step of the beat that is playing. */
function captureHit(id, value) {
  const sd = stepSeconds(project);
  const latency = ctx.outputLatency || ctx.baseLatency || 0;
  const stepsFromNext = Math.round((ctx.currentTime - latency - transport.nextTime) / sd);
  const index = ((transport.step + stepsFromNext) % STEPS + STEPS) % STEPS;
  project.tracks[id].steps[index] = value;
  changed();
  renderTrack();
  renderOverview();
}

/* ---------- Voice recording ---------- */
const recorder = { active: false, starting: false };
let take = null;

const WORKLET = `
class Tap extends AudioWorkletProcessor {
  constructor() { super(); this.buf = new Float32Array(2048); this.n = 0; this.first = 0; }
  process(inputs) {
    const ch = inputs[0] && inputs[0][0];
    for (let i = 0; i < 128; i++) {
      if (this.n === 0) this.first = currentFrame + i;
      this.buf[this.n++] = ch ? ch[i] : 0;
      if (this.n === this.buf.length) { this.port.postMessage({ frame: this.first, data: this.buf.slice(0) }); this.n = 0; }
    }
    return true;
  }
}
registerProcessor('beats-tap', Tap);`;

let workletReady = null;
async function makeTap(onChunk) {
  if (ctx.audioWorklet) {
    try {
      if (!workletReady) workletReady = ctx.audioWorklet.addModule(URL.createObjectURL(new Blob([WORKLET], { type: 'application/javascript' })));
      await workletReady;
      const node = new AudioWorkletNode(ctx, 'beats-tap');
      node.port.onmessage = e => onChunk(e.data.frame, e.data.data);
      return node;
    } catch (e) { workletReady = null; }
  }
  // Older phones
  const node = ctx.createScriptProcessor(2048, 1, 1);
  node.onaudioprocess = e => {
    const start = Math.round((e.playbackTime !== undefined ? e.playbackTime : ctx.currentTime) * ctx.sampleRate) - 2048;
    onChunk(start, new Float32Array(e.inputBuffer.getChannelData(0)));
  };
  return node;
}

async function startRecording() {
  if (recorder.active || recorder.starting) return;
  if (take) {
    const ok = await dialog({ title: 'Record again?', text: 'Your unsaved take will be deleted.', ok: 'Record' });
    if (!ok) return;
  }
  recorder.starting = true;
  stopTransport();
  stopPreview();
  audio();
  $('recStatus').textContent = 'Opening microphone…';
  let stream;
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    await ctx.resume();
    const chunks = [];
    const source = ctx.createMediaStreamSource(stream);
    const tap = await makeTap((frame, data) => {
      chunks.push({ frame, data });
      let peak = 0;
      for (let i = 0; i < data.length; i += 8) peak = Math.max(peak, Math.abs(data[i]));
      if (recorder.active) $('recMeter').style.width = Math.min(100, peak * 140) + '%';
    });
    const mute = ctx.createGain();
    mute.gain.value = 0;
    source.connect(tap);
    tap.connect(mute);
    mute.connect(ctx.destination);

    take = null;
    $('takeCard').hidden = true;
    const beatLength = 60 / project.bpm;
    const firstClick = ctx.currentTime + 0.25;
    for (let i = 0; i < 4; i++) {
      const src = ctx.createBufferSource();
      src.buffer = sounds.click;
      src.playbackRate.value = i === 0 ? 1.5 : 1;
      src.connect(master);
      src.start(firstClick + i * beatLength);
      live.add(src);
    }
    const startTime = firstClick + 4 * beatLength;
    Object.assign(recorder, { active: true, chunks, source, tap, mute, stream, startTime, project: clone(project) });
    // The count-in clicks live in the same set as the beat, so keep them when the beat starts.
    startTransport(startTime);
    recorder.timer = setInterval(updateRecordClock, 100);
    $('recButton').classList.add('on');
    $('recButton').setAttribute('aria-label', 'Stop recording');
    keepAwake(true);
  } catch (e) {
    if (stream) stream.getTracks().forEach(t => t.stop());
    $('recStatus').textContent = 'Tap the red button to start';
    toast(e && e.name === 'NotAllowedError'
      ? 'Allow the microphone for Beats, then tap record again.'
      : 'Could not open the microphone.');
  } finally {
    recorder.starting = false;
  }
}

function updateRecordClock() {
  const t = ctx.currentTime - recorder.startTime;
  $('recTime').textContent = clock(Math.max(0, t));
  $('recStatus').textContent = t < 0 ? 'Get ready… ' + Math.ceil(-t / (60 / recorder.project.bpm)) : 'Recording — tap to stop';
  $('nowPlaying').textContent = 'Recording';
  if (t >= MAX_RECORD_SECONDS) { stopRecording(); toast('Maximum length reached (4 minutes).'); }
}

function stopRecording() {
  if (!recorder.active) return;
  recorder.active = false;
  clearInterval(recorder.timer);
  const seconds = ctx.currentTime - recorder.startTime;
  stopTransport();
  recorder.tap.disconnect();
  recorder.source.disconnect();
  recorder.mute.disconnect();
  recorder.stream.getTracks().forEach(t => t.stop());
  $('recButton').classList.remove('on');
  $('recButton').setAttribute('aria-label', 'Start recording');
  $('recMeter').style.width = '0';
  keepAwake(false);

  const chunks = recorder.chunks;
  if (seconds < 1 || !chunks.length) {
    $('recStatus').textContent = 'Too short. Tap the red button to try again';
    $('recTime').textContent = '0:00';
    return;
  }
  const first = chunks[0].frame;
  const last = chunks[chunks.length - 1];
  const data = new Float32Array(Math.max(0, last.frame + last.data.length - first));
  chunks.forEach(c => { if (c.frame >= first) data.set(c.data.subarray(0, data.length - (c.frame - first)), c.frame - first); });
  take = { data, startSample: Math.round(recorder.startTime * ctx.sampleRate) - first, seconds, project: recorder.project };
  recorder.chunks = [];
  $('takeCard').hidden = false;
  $('recStatus').textContent = 'Done. Play your take below';
  $('takeCard').scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

const voiceSettings = () => ({
  data: take.data, startSample: take.startSample,
  volume: $('voiceVol').value / 100, beatVolume: $('beatVol').value / 100, shift: $('voiceShift').value / 1000
});

/* ---------- Playing finished audio ---------- */
let previewSource = null, previewButton = null, previewToken = 0;
function stopPreview() {
  previewToken++;
  if (previewSource) { previewSource.onended = null; try { previewSource.stop(); } catch (e) { /* done */ } previewSource = null; }
  if (previewButton) { previewButton.textContent = previewButton.dataset.label; previewButton = null; }
}
async function playBuffer(makeBuffer, node) {
  if (previewButton === node) return stopPreview();
  if (recorder.active) return toast('Stop recording first.');
  stopTransport();
  stopPreview();
  audio();
  const token = previewToken;
  node.dataset.label = node.dataset.label || node.textContent;
  previewButton = node;
  node.textContent = 'Stop';
  try {
    const buffer = await makeBuffer();
    if (token !== previewToken) return;
    previewSource = ctx.createBufferSource();
    previewSource.buffer = buffer;
    previewSource.connect(ctx.destination);
    previewSource.onended = stopPreview;
    previewSource.start();
  } catch (e) {
    stopPreview();
    toast('Could not play this.');
  } finally {
    busy('');
  }
}

/* ---------- Saving to the library and the phone ---------- */
const native = window.BeatsNative;
function keepAwake(on) { if (native) native.keepAwake(on); }

const safeFileName = name => (name.replace(/[^\p{L}\p{N} _-]/gu, '').trim() || 'Beats song') + '.wav';
const toBase64 = blob => new Promise((resolve, reject) => {
  const r = new FileReader();
  r.onload = () => resolve(r.result.slice(r.result.indexOf(',') + 1));
  r.onerror = () => reject(r.error);
  r.readAsDataURL(blob);
});

/* Copies a song to the phone's Music/Beats folder. Returns its address, or null if it failed. */
async function saveToPhone(song) {
  if (!native) {
    const a = el('a');
    a.href = URL.createObjectURL(song.blob);
    a.download = safeFileName(song.name);
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 30000);
    return 'download';
  }
  native.beginFile(safeFileName(song.name));
  const size = 384 * 1024;
  for (let at = 0; at < song.blob.size; at += size) {
    if (!native.appendFile(await toBase64(song.blob.slice(at, at + size)))) return null;
  }
  const result = native.finishFile();
  if (result.startsWith('ERR:')) {
    toast(result === 'ERR:permission' ? 'Allow storage access, then tap Share to save it.' : 'Could not save to your phone.');
    return null;
  }
  return result;
}

async function saveSong(name, makeBuffer) {
  busy('Mixing your song…');
  try {
    await nextFrame();
    const buffer = await makeBuffer();
    const blob = encodeWav(buffer);
    const song = { id: newId(), name, date: Date.now(), seconds: buffer.duration, blob, uri: null };
    await db.put('songs', song.id, song);
    busy('Saving to your phone…');
    await nextFrame();
    song.uri = await saveToPhone(song);
    if (song.uri) {
      await db.put('songs', song.id, song);
      toast(native ? 'Saved. Find it in Library, or in Music/Beats on your phone.' : 'Saved to Library and downloaded.');
    }
    await renderLibrary();
    return true;
  } catch (e) {
    toast('Could not save the song. Phone storage may be full.');
    return false;
  } finally {
    busy('');
  }
}

async function makeSongFromBeat() {
  if (recorder.active) return toast('Stop recording first.');
  if (!TRACKS.some(t => !project.tracks[t.id].mute && project.tracks[t.id].steps.some(v => v !== null))) {
    return toast('Your beat is empty. Tap some boxes first.');
  }
  const loop = stepSeconds(project) * STEPS;
  const loops = await dialog({
    title: 'How long?', ok: 'Next',
    choices: [8, 16, 24, 40].map(n => ({ value: n, label: 'About ' + clock(n * loop) }))
  });
  if (!loops) return;
  const name = await dialog({ title: 'Name your song', input: project.style + ' beat', ok: 'Save' });
  if (name === null) return;
  const snapshot = clone(project);
  stopTransport();
  await saveSong(name, () => renderSong(audio().sampleRate, sounds, samples, snapshot, loops * loop, null));
}

async function shareSong(song) {
  if (native) {
    if (!song.uri || !native.exists(song.uri)) {
      busy('Saving to your phone…');
      try { song.uri = await saveToPhone(song); } finally { busy(''); }
      if (!song.uri) return;
      await db.put('songs', song.id, song);
    }
    native.share(song.uri);
    return;
  }
  const file = new File([song.blob], safeFileName(song.name), { type: 'audio/wav' });
  if (navigator.canShare && navigator.canShare({ files: [file] })) navigator.share({ files: [file] }).catch(() => {});
  else saveToPhone(song);
}

/* ---------- Library screen ---------- */
function listItem(title, detail, actions) {
  const item = el('div', 'item');
  item.appendChild(el('b', '', title));
  item.appendChild(el('small', '', detail));
  const row = el('div', 'row');
  actions.forEach(a => row.appendChild(a));
  item.appendChild(row);
  return item;
}
function fill(box, items, emptyText) {
  box.replaceChildren(...(items.length ? items : [el('p', 'empty-note', emptyText)]));
}
const day = t => new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });

async function renderLibrary() {
  const songs = (await db.all('songs')).sort((a, b) => b.date - a.date);
  fill($('songList'), songs.map(song => {
    const play = button('ghost grow', 'Play', () => playBuffer(
      async () => ctx.decodeAudioData(await song.blob.arrayBuffer()), play));
    return listItem(song.name, clock(song.seconds) + ' · ' + day(song.date), [
      play,
      button('ghost grow', 'Share', () => shareSong(song)),
      button('ghost', 'Delete', async () => {
        const ok = await dialog({ title: 'Delete ' + song.name + '?', text: 'It is removed from this list. A copy already in your Music/Beats folder stays.', ok: 'Delete' });
        if (!ok) return;
        stopPreview();
        await db.del('songs', song.id);
        renderLibrary();
      })
    ]);
  }), 'No songs yet. Record your voice, or make a song from a beat.');

  const beats = (await db.all('beats')).sort((a, b) => b.date - a.date);
  fill($('beatList'), beats.map(beat => listItem(beat.name, beat.project.style + ' · ' + beat.project.bpm + ' BPM · ' + day(beat.date), [
    button('ghost grow', 'Open', async () => {
      if (recorder.active) return toast('Stop recording first.');
      if (dirty && !await dialog({ title: 'Open ' + beat.name + '?', text: 'This replaces the beat on screen.', ok: 'Open' })) return;
      project = clone(beat.project);
      dirty = false;
      persist();
      renderAll();
      showView('studio');
    }),
    button('ghost', 'Delete', async () => {
      if (!await dialog({ title: 'Delete ' + beat.name + '?', ok: 'Delete' })) return;
      await db.del('beats', beat.id);
      renderLibrary();
    })
  ])), 'No saved beats yet. Tap "Save beat" at the top.');

  fill($('myStyleList'), myStyles.map(style => listItem(style.name, style.project.bpm + ' BPM', [
    button('ghost grow', 'Use', async () => { await chooseStyle(style); showView('studio'); }),
    button('ghost', 'Delete', async () => {
      if (!await dialog({ title: 'Delete the style ' + style.name + '?', ok: 'Delete' })) return;
      myStyles = myStyles.filter(s => s !== style);
      await db.put('kv', 'styles', myStyles);
      renderStyles();
      renderLibrary();
    })
  ])), 'Add one with "+ My style" in the Studio.');
}

async function saveBeat() {
  const name = await dialog({ title: 'Save beat', input: project.style + ' beat', ok: 'Save' });
  if (name === null) return;
  try {
    const id = newId();
    await db.put('beats', id, { id, name, date: Date.now(), project: clone(project) });
    dirty = false;
    persist();
    renderLibrary();
    toast('Beat saved in Library.');
  } catch (e) {
    toast('Could not save. Phone storage may be full.');
  }
}

/* ---------- Own sounds screen ---------- */
let loadingSlot = null;
function renderSlots() {
  const box = $('slots');
  box.replaceChildren();
  TRACKS.filter(t => t.type === 'sample').forEach(t => {
    const s = samples[t.id];
    const card = el('div', 'card');
    card.appendChild(el('h2', '', t.name));
    const load = button('ghost grow', s ? 'Change' : 'Load a sound', () => {
      loadingSlot = t.id;
      $('soundFile').value = '';
      $('soundFile').click();
    });
    const row = el('div', 'row');
    if (!s) {
      row.appendChild(load);
      card.appendChild(row);
      box.appendChild(card);
      return;
    }
    card.appendChild(el('p', 'hint', s.name + ' · ' + s.buffer.duration.toFixed(1) + ' seconds'));
    const slider = (label, key, min, max, step, shown) => {
      const wrap = el('label', 'slider', label);
      const input = el('input');
      Object.assign(input, { type: 'range', min, max, step });
      input.value = s[key];
      const out = el('output', '', shown(s[key]));
      input.addEventListener('input', () => {
        let v = Number(input.value);
        if (key === 'start') v = Math.min(v, s.end - 0.005);
        if (key === 'end') v = Math.max(v, s.start + 0.005);
        input.value = v;
        s[key] = v;
        out.textContent = shown(v);
      });
      input.addEventListener('change', () => { storeSound(t.id); preview(t.id, 1); });
      wrap.append(input, out);
      card.appendChild(wrap);
    };
    const seconds = v => (v * s.buffer.duration).toFixed(2) + 's';
    slider('Start', 'start', 0, 1, 0.001, seconds);
    slider('End', 'end', 0, 1, 0.001, seconds);
    slider('Pitch', 'pitch', -12, 12, 1, v => (v > 0 ? '+' : '') + v);
    row.appendChild(button('primary grow', 'Hear it', () => preview(t.id, 1)));
    row.appendChild(load);
    row.appendChild(button('ghost', 'Remove', async () => {
      if (!await dialog({ title: 'Remove ' + s.name + '?', ok: 'Remove' })) return;
      delete samples[t.id];
      await db.del('sounds', t.id);
      renderAll();
    }));
    card.appendChild(row);
    box.appendChild(card);
  });
}

function storeSound(id) {
  const s = samples[id];
  return db.put('sounds', id, { id, name: s.name, file: s.file, start: s.start, end: s.end, pitch: s.pitch })
    .catch(() => toast('Could not save this sound.'));
}

async function loadSoundFile(file) {
  if (!file || !loadingSlot) return;
  if (file.size > MAX_SOUND_BYTES) return toast('That file is too big. Choose one under 15 MB.');
  busy('Loading sound…');
  try {
    const bytes = await file.arrayBuffer();
    const buffer = await audio().decodeAudioData(bytes.slice(0));
    const name = file.name.replace(/\.[^.]+$/, '').slice(0, 24) || 'My sound';
    samples[loadingSlot] = { name, file: new Blob([bytes]), buffer, start: 0, end: 1, pitch: 0 };
    await storeSound(loadingSlot);
    renderAll();
    preview(loadingSlot, 1);
  } catch (e) {
    toast('That file could not be read. Try an MP3 or WAV.');
  } finally {
    busy('');
  }
}

/* ---------- Navigation ---------- */
function showView(name) {
  document.querySelectorAll('.view').forEach(v => v.classList.toggle('active', v.id === 'view-' + name));
  document.querySelectorAll('nav button').forEach(b => b.classList.toggle('on', b.dataset.view === name));
  document.querySelector('main').scrollTop = 0;
}

function renderAll() {
  renderStyles();
  renderTrackChips();
  renderTrack();
  renderOverview();
  renderTempo();
  renderPads();
  renderSlots();
}

/* Called by the Android app. */
window.beatsBack = () => {
  if (!$('busy').hidden) return true;
  if (dialogDone) { dialogDone(false); return true; }
  if (recorder.active) { stopRecording(); return true; }
  if (!$('view-studio').classList.contains('active')) { showView('studio'); return true; }
  return false;
};
window.beatsPause = () => {
  if (recorder.active) stopRecording();
  stopTransport();
  stopPreview();
  persist();
};
document.addEventListener('visibilitychange', () => { if (document.hidden) window.beatsPause(); });

async function start() {
  for (let i = 0; i < 16; i++) $('dots').appendChild(el('i'));
  document.querySelectorAll('nav button').forEach(b => b.addEventListener('click', () => showView(b.dataset.view)));
  $('play').addEventListener('click', () => {
    if (recorder.active) return stopRecording();
    if (transport.playing) stopTransport(); else startTransport();
  });
  holdRepeat($('slower'), () => changeTempo(-1));
  holdRepeat($('faster'), () => changeTempo(1));
  [...$('barSeg').children].forEach(b => b.addEventListener('click', () => {
    bar = Number(b.dataset.bar);
    renderTrack();
    renderOverview();
  }));
  $('trackVol').addEventListener('input', e => { project.tracks[selected].vol = e.target.value / 100; changed(); });
  $('trackVol').addEventListener('change', () => preview(selected, needsNote(trackInfo(selected)) ? noteFor[selected] : 1));
  $('muteTrack').addEventListener('click', () => {
    project.tracks[selected].mute = !project.tracks[selected].mute;
    changed(); renderTrack(); renderOverview();
  });
  $('clearTrack').addEventListener('click', async () => {
    const name = trackLabel(trackInfo(selected));
    if (!await dialog({ title: 'Clear ' + name + '?', text: 'Removes it from both bars.', ok: 'Clear' })) return;
    project.tracks[selected].steps.fill(null);
    changed(); renderTrack(); renderOverview();
  });
  $('copyBar').addEventListener('click', () => {
    const steps = project.tracks[selected].steps;
    for (let i = 0; i < 16; i++) steps[16 + i] = steps[i];
    changed(); renderTrack(); renderOverview();
    toast('Bar 1 copied to bar 2.');
  });
  $('swing').addEventListener('input', e => {
    if (recorder.active) return renderTempo();
    project.swing = e.target.value / 100; changed(); renderTempo();
  });
  $('capture').addEventListener('click', () => {
    capture = !capture;
    $('capture').classList.toggle('on', capture);
    $('capture').textContent = 'Record my taps into the beat: ' + (capture ? 'ON' : 'OFF');
  });
  $('makeSong').addEventListener('click', makeSongFromBeat);
  $('saveBeat').addEventListener('click', saveBeat);
  $('newBeat').addEventListener('click', async () => {
    if (recorder.active) return toast('Stop recording first.');
    if (dirty && !await dialog({ title: 'Start an empty beat?', text: 'This replaces the beat on screen.', ok: 'Start' })) return;
    project = emptyProject();
    dirty = false; persist(); renderAll(); showView('studio');
  });
  $('soundFile').addEventListener('change', e => loadSoundFile(e.target.files[0]));

  $('recButton').addEventListener('click', () => recorder.active ? stopRecording() : startRecording());
  const showShift = () => { $('shiftOut').textContent = $('voiceShift').value + ' ms'; };
  $('voiceShift').addEventListener('input', () => { showShift(); stopPreview(); });
  $('voiceShift').addEventListener('change', () => db.put('kv', 'shift', Number($('voiceShift').value)));
  ['voiceVol', 'beatVol'].forEach(id => $(id).addEventListener('input', stopPreview));
  const renderTake = () => renderSong(ctx.sampleRate, sounds, samples, take.project, take.seconds, voiceSettings());
  $('playTake').addEventListener('click', () => take && playBuffer(async () => {
    busy('Mixing…');
    await nextFrame();
    return renderTake();
  }, $('playTake')));
  $('saveTake').addEventListener('click', async () => {
    if (!take) return;
    stopPreview();
    const name = await dialog({ title: 'Name your song', input: 'My ' + take.project.style + ' song', ok: 'Save' });
    if (name === null || !take) return;
    if (await saveSong(name, renderTake)) {
      take = null;
      $('takeCard').hidden = true;
      $('recStatus').textContent = 'Saved. Find it in Library';
    }
  });
  $('dropTake').addEventListener('click', async () => {
    if (!await dialog({ title: 'Delete this take?', ok: 'Delete' })) return;
    stopPreview();
    take = null;
    $('takeCard').hidden = true;
    $('recStatus').textContent = 'Tap the red button to start';
    $('recTime').textContent = '0:00';
  });

  let shift = 120;
  try {
    audio();
    const saved = await db.get('kv', 'current');
    if (saved) { project = saved.project; dirty = saved.dirty; }
    myStyles = (await db.get('kv', 'styles')) || [];
    const storedShift = await db.get('kv', 'shift');
    if (storedShift !== undefined) shift = storedShift;
    for (const s of await db.all('sounds')) {
      try {
        samples[s.id] = { ...s, buffer: await ctx.decodeAudioData(await s.file.arrayBuffer()) };
      } catch (e) { /* skip a damaged sound */ }
    }
  } catch (e) {
    toast('Could not open saved work.');
  }
  $('voiceShift').value = shift;
  showShift();
  renderAll();
  renderLibrary().catch(() => {});
  document.body.dataset.ready = '1';
}
start();
