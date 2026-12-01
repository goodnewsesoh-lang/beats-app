/* Beats sound engine: built-in sounds, style patterns, scheduling and WAV export. */
'use strict';

const STEPS = 32;               // 2 bars of 16 steps
const NOTES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
const CHORDS = ['C', 'Cm', 'D', 'Dm', 'Eb', 'E', 'Em', 'F', 'Fm', 'G', 'Gm', 'Ab', 'A', 'Am', 'Bb', 'Bm'];

const TRACKS = [
  { id: 'kick', name: 'Kick', type: 'drum', color: '#ff8a3d' },
  { id: 'snare', name: 'Snare', type: 'drum', color: '#ffb23d' },
  { id: 'clap', name: 'Clap', type: 'drum', color: '#ff6b6b' },
  { id: 'hat', name: 'Hi-hat', type: 'drum', color: '#b983ff' },
  { id: 'openhat', name: 'Open hat', type: 'drum', color: '#9b6bff' },
  { id: 'shaker', name: 'Shaker', type: 'drum', color: '#7f8cff' },
  { id: 'rim', name: 'Rim', type: 'drum', color: '#ff5fa2' },
  { id: 'conga', name: 'Conga', type: 'drum', color: '#e56bff' },
  { id: 'log', name: 'Log drum', type: 'note', color: '#ff9f1c' },
  { id: 'bass', name: 'Bass', type: 'note', color: '#8b5cf6' },
  { id: 'keys', name: 'Keys', type: 'chord', color: '#22d3ee' },
  { id: 'my1', name: 'My sound 1', type: 'sample', color: '#34d399' },
  { id: 'my2', name: 'My sound 2', type: 'sample', color: '#a3e635' },
  { id: 'my3', name: 'My sound 3', type: 'sample', color: '#facc15' },
  { id: 'my4', name: 'My sound 4', type: 'sample', color: '#f472b6' }
];

const DEFAULT_VOL = {
  kick: 0.95, snare: 0.7, clap: 0.6, hat: 0.4, openhat: 0.35, shaker: 0.35, rim: 0.55,
  conga: 0.55, log: 0.7, bass: 0.65, keys: 0.45, my1: 0.8, my2: 0.8, my3: 0.8, my4: 0.8
};

/* ---------- Styles. Each string is one bar (16 steps); two strings = two bars. ---------- */
const STYLES = [
  { name: 'Afrobeats', bpm: 104, swing: 0.12,
    drums: { kick: ['x.....x...x.....', 'x.....x...x...x.'], rim: ['...x..x...x.x...'], clap: ['....x.......x...'],
             shaker: ['x.xxx.xxx.xxx.xx'], conga: ['..........x...xx'] },
    bass: ['0:A,6:A,10:E', '0:F,6:F,10:G'], keys: ['0:Am,8:Em', '0:F,8:G'] },
  { name: 'Amapiano', bpm: 112, swing: 0.1,
    drums: { kick: ['x...x...x...x...'], shaker: ['xxxxxxxxxxxxxxxx'], rim: ['...x..x....x..x.'],
             openhat: ['..x...x...x...x.'], clap: ['............x...'] },
    log: ['3:A,6:A,10:C,13:D', '2:F,3:F,7:E,11:G,14:E'], keys: ['0:Am,10:Dm', '0:F,10:Em'] },
  { name: 'Hip-hop', bpm: 90, swing: 0.16,
    drums: { kick: ['x......x..x.....', 'x......x..xx....'], snare: ['....x.......x...'], hat: ['x.x.x.x.x.x.x.x.'] },
    bass: ['0:C,7:C,10:D#', '0:G#,7:G#,10:G'], keys: ['0:Cm', '0:Ab'] },
  { name: 'Drill', bpm: 142, swing: 0,
    drums: { kick: ['x......x.x......', '..x....x......x.'], snare: ['........x.......', '........x....x..'],
             hat: ['x..x..x.x..x..x.', 'x..x..x.x..xxxxx'], rim: ['......x.........'] },
    bass: ['0:C#,7:C#,9:E', '2:A,7:B,14:C#'] },
  { name: 'R&B', bpm: 76, swing: 0.14,
    drums: { kick: ['x.....x...x.....', 'x......x..x.....'], clap: ['....x.......x...'], hat: ['x.x.x.x.x.x.x.xx'] },
    bass: ['0:D,10:D', '0:A#,10:C'], keys: ['0:Dm,8:Gm', '0:Bb,8:C'] },
  { name: 'Pop', bpm: 116, swing: 0,
    drums: { kick: ['x...x...x...x...'], clap: ['....x.......x...'], hat: ['..x...x...x...x.'] },
    bass: ['0:C,3:C,6:C,8:G,11:G,14:G', '0:A,3:A,6:A,8:F,11:F,14:F'], keys: ['0:C,8:G', '0:Am,8:F'] },
  { name: 'Gospel', bpm: 98, swing: 0.28,
    drums: { kick: ['x.....x.x.......', 'x.....x.x.x.....'], snare: ['....x.......x...'], hat: ['x.xxx.xxx.xxx.xx'],
             clap: ['....x.......x...'], openhat: ['..............x.'] },
    bass: ['0:C,6:E,8:F,14:F#', '0:G,6:G,8:C,14:B'], keys: ['0:C,6:Em,8:F', '0:G,8:C'] },
  { name: 'Highlife', bpm: 120, swing: 0.08,
    drums: { kick: ['x.......x.......'], rim: ['x..x..x...x.x...'], shaker: ['x.xxx.xxx.xxx.xx'], conga: ['..x...xx..x...xx'] },
    bass: ['0:C,3:E,8:F,11:A', '0:G,3:B,8:C,11:G'], keys: ['2:C,6:C,10:F,14:F', '2:G,6:G,10:C,14:C'] },
  { name: 'Reggae', bpm: 76, swing: 0.1,
    drums: { kick: ['........x.......'], rim: ['........x.......'], hat: ['x.x.x.x.x.x.x.x.'] },
    bass: ['0:A,3:A,6:C,10:E', '0:D,3:D,6:F,10:E'], keys: ['4:Am,12:Am', '4:Dm,12:Em'] },
  { name: 'Dancehall', bpm: 96, swing: 0,
    drums: { kick: ['x...x...x...x...'], snare: ['...x..x....x..x.'], hat: ['x.x.x.x.x.x.x.x.'] },
    bass: ['0:G,3:G,6:A#,8:G,11:D', '0:D#,3:D#,6:F,8:D,11:D'] }
];

function emptyProject(name) {
  const tracks = {};
  TRACKS.forEach(t => { tracks[t.id] = { vol: DEFAULT_VOL[t.id], mute: false, steps: new Array(STEPS).fill(null) }; });
  return { style: name || 'My beat', bpm: 100, swing: 0, tracks };
}

function projectFromStyle(style) {
  const p = emptyProject(style.name);
  p.bpm = style.bpm;
  p.swing = style.swing;
  Object.keys(style.drums).forEach(id => {
    const bars = style.drums[id];
    for (let i = 0; i < STEPS; i++) {
      const bar = bars[Math.floor(i / 16) % bars.length];
      if (bar[i % 16] === 'x') p.tracks[id].steps[i] = 1;
    }
  });
  ['log', 'bass', 'keys'].forEach(id => {
    if (!style[id]) return;
    style[id].forEach((bar, b) => bar.split(',').forEach(item => {
      const [step, note] = item.split(':');
      p.tracks[id].steps[b * 16 + Number(step)] = note;
    }));
  });
  return p;
}

/* ---------- Built-in sounds, generated on the phone so no files or internet are needed. ---------- */
function makeBuiltInSounds(ctx) {
  const sr = ctx.sampleRate;
  let seed = 1234567;
  const noise = () => { seed = (seed * 16807) % 2147483647; return seed / 1073741823.5 - 1; };

  function biquad(type, freq, q) {
    const w = 2 * Math.PI * freq / sr, c = Math.cos(w), a = Math.sin(w) / (2 * q);
    let b0, b1, b2;
    if (type === 'hp') { b0 = (1 + c) / 2; b1 = -(1 + c); b2 = b0; }
    else { b0 = a; b1 = 0; b2 = -a; }
    const a0 = 1 + a, a1 = -2 * c, a2 = 1 - a;
    let x1 = 0, x2 = 0, y1 = 0, y2 = 0;
    return x => {
      const y = (b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
      x2 = x1; x1 = x; y2 = y1; y1 = y;
      return y;
    };
  }

  function make(seconds, fn) {
    const n = Math.floor(seconds * sr);
    const buf = ctx.createBuffer(1, n, sr);
    const d = buf.getChannelData(0);
    for (let i = 0; i < n; i++) d[i] = fn(i / sr);
    let peak = 0;
    for (let i = 0; i < n; i++) peak = Math.max(peak, Math.abs(d[i]));
    const fade = Math.min(n, Math.floor(0.01 * sr));
    for (let i = 0; i < n; i++) d[i] *= 0.9 / (peak || 1);
    for (let i = 0; i < fade; i++) d[n - 1 - i] *= i / fade;
    return buf;
  }

  // A sine whose pitch slides from f0 to f1.
  function sweep(f0, f1, rate) {
    let phase = 0;
    return t => { phase += 2 * Math.PI * (f1 + (f0 - f1) * Math.exp(-t * rate)) / sr; return Math.sin(phase); };
  }

  const s = {};
  { const o = sweep(160, 46, 28); s.kick = make(0.45, t => Math.tanh(1.6 * o(t)) * Math.exp(-t * 8)); }
  { const bp = biquad('bp', 2200, 0.7), o = sweep(260, 180, 30);
    s.snare = make(0.28, t => 1.6 * bp(noise()) * Math.exp(-t * 18) + 0.6 * o(t) * Math.exp(-t * 25)); }
  { const bp = biquad('bp', 1300, 1.2);
    s.clap = make(0.3, t => {
      const burst = t < 0.036 ? Math.exp(-(t % 0.012) * 300) : Math.exp(-(t - 0.036) * 20);
      return bp(noise()) * burst;
    }); }
  { const hp = biquad('hp', 7500, 0.8); s.hat = make(0.09, t => hp(noise()) * Math.exp(-t * 60)); }
  { const hp = biquad('hp', 7000, 0.8); s.openhat = make(0.4, t => hp(noise()) * Math.exp(-t * 9)); }
  { const hp = biquad('hp', 5200, 1); s.shaker = make(0.12, t => hp(noise()) * Math.min(1, t / 0.025) * Math.exp(-Math.max(0, t - 0.025) * 45)); }
  s.rim = make(0.08, t => (Math.sin(2 * Math.PI * 1750 * t) + 0.6 * Math.sin(2 * Math.PI * 480 * t)) * Math.exp(-t * 90));
  { const o = sweep(330, 220, 35); s.conga = make(0.35, t => o(t) * Math.exp(-t * 13)); }
  { const o = sweep(190, 65.41, 32);
    s.log = make(0.55, t => Math.tanh(2.4 * o(t)) * Math.min(1, t / 0.003) * Math.exp(-t * 6)); }
  s.bass = make(0.6, t => {
    const w = 2 * Math.PI * 65.41 * t;
    return (Math.sin(w) + 0.45 * Math.sin(2 * w) + 0.2 * Math.sin(3 * w)) * Math.min(1, t / 0.008) * Math.exp(-t * 4);
  });
  s.keys = make(1.1, t => {
    const w = 2 * Math.PI * 261.63 * t;
    return (Math.sin(w) + 0.4 * Math.sin(2 * w) * Math.exp(-t * 5) + 0.15 * Math.sin(4 * w) * Math.exp(-t * 9))
      * Math.min(1, t / 0.006) * Math.exp(-t * 3);
  });
  s.click = make(0.05, t => Math.sin(2 * Math.PI * 1200 * t) * Math.exp(-t * 80));
  return s;
}

const noteIndex = name => {
  const flats = { Db: 1, Eb: 3, Gb: 6, Ab: 8, Bb: 10 };
  return name in flats ? flats[name] : NOTES.indexOf(name);
};

/* Plays one sound on a track at an exact time. `samples` holds the user's own sounds. */
function playHit(ctx, dest, sounds, samples, trackId, value, when, volume, registry) {
  const track = TRACKS.find(t => t.id === trackId);
  const voices = [];
  if (track.type === 'sample') {
    const s = samples[trackId];
    if (!s || !s.buffer) return;
    const start = s.start * s.buffer.duration;
    const length = Math.max(0.02, (s.end - s.start) * s.buffer.duration);
    voices.push({ buffer: s.buffer, rate: Math.pow(2, s.pitch / 12), offset: start, length, gain: 1 });
  } else if (track.type === 'note') {
    let n = noteIndex(String(value));
    if (n < 0) n = 0;
    if (n > 7) n -= 12;   // keep low notes in a comfortable range
    voices.push({ buffer: sounds[trackId], rate: Math.pow(2, n / 12), gain: 1 });
  } else if (track.type === 'chord') {
    const name = String(value);
    const minor = name.length > 1 && name.endsWith('m');
    let root = noteIndex(minor ? name.slice(0, -1) : name);
    if (root < 0) root = 0;
    if (root > 6) root -= 12;
    [0, minor ? 3 : 4, 7].forEach(i => voices.push({ buffer: sounds.keys, rate: Math.pow(2, (root + i) / 12), gain: 0.45 }));
  } else {
    voices.push({ buffer: sounds[trackId], rate: 1, gain: 1 });
  }
  voices.forEach(v => {
    const src = ctx.createBufferSource();
    src.buffer = v.buffer;
    src.playbackRate.value = v.rate;
    const g = ctx.createGain();
    g.gain.value = volume * v.gain;
    src.connect(g);
    g.connect(dest);
    if (v.length !== undefined) {
      const dur = v.length / v.rate;
      const fade = Math.min(0.008, dur / 4);
      g.gain.setValueAtTime(volume * v.gain, when + dur - fade);
      g.gain.linearRampToValueAtTime(0, when + dur);
      src.start(when, v.offset, v.length);
    } else {
      src.start(when);
    }
    if (registry) {
      registry.add(src);
      src.onended = () => { registry.delete(src); src.disconnect(); g.disconnect(); };
    }
  });
}

const stepSeconds = project => 60 / project.bpm / 4;
const swingDelay = (project, step) => (step % 2 ? project.swing * stepSeconds(project) : 0);

function scheduleStep(ctx, dest, sounds, samples, project, step, time, registry) {
  const when = time + swingDelay(project, step);
  TRACKS.forEach(t => {
    const tr = project.tracks[t.id];
    const value = tr.steps[step];
    if (!tr.mute && value !== null && value !== undefined) {
      playHit(ctx, dest, sounds, samples, t.id, value, when, tr.vol, registry);
    }
  });
}

function makeMaster(ctx) {
  const input = ctx.createGain();
  input.gain.value = 0.74;
  const comp = ctx.createDynamicsCompressor();
  comp.threshold.value = -10;
  comp.knee.value = 8;
  comp.ratio.value = 6;
  comp.attack.value = 0.003;
  comp.release.value = 0.2;
  input.connect(comp);
  comp.connect(ctx.destination);
  return input;
}

/* Mix the beat (and optionally a voice take) into one stereo buffer, faster than real time. */
async function renderSong(sampleRate, sounds, samples, project, seconds, voice) {
  const tail = 1.2;
  const Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
  const off = new Offline(2, Math.ceil((seconds + tail) * sampleRate), sampleRate);
  const master = makeMaster(off);
  const beat = off.createGain();
  beat.gain.value = voice ? voice.beatVolume : 1;
  beat.connect(master);
  const sd = stepSeconds(project);
  for (let i = 0; i * sd < seconds - 0.001; i++) {
    scheduleStep(off, beat, sounds, samples, project, i % STEPS, i * sd, null);
  }
  if (voice) {
    const buf = off.createBuffer(1, voice.data.length, sampleRate);
    buf.getChannelData(0).set(voice.data);
    const src = off.createBufferSource();
    src.buffer = buf;
    const g = off.createGain();
    g.gain.value = voice.volume;
    src.connect(g);
    g.connect(master);
    // Where in the recording the first beat is, adjusted by the "voice timing" slider.
    const offset = voice.startSample / sampleRate + voice.shift;
    if (offset >= 0) src.start(0, Math.min(offset, buf.duration));
    else src.start(-offset, 0);
    src.stop(seconds + 0.05);
  }
  return off.startRendering();
}

function encodeWav(buffer) {
  const channels = buffer.numberOfChannels, n = buffer.length, sr = buffer.sampleRate;
  const data = [];
  let peak = 0;
  for (let c = 0; c < channels; c++) {
    const d = buffer.getChannelData(c);
    data.push(d);
    for (let i = 0; i < n; i++) { const a = Math.abs(d[i]); if (a > peak) peak = a; }
  }
  const scale = peak > 0.98 ? 0.98 / peak : 1;
  const out = new ArrayBuffer(44 + n * channels * 2);
  const view = new DataView(out);
  const text = (at, s) => { for (let i = 0; i < s.length; i++) view.setUint8(at + i, s.charCodeAt(i)); };
  text(0, 'RIFF'); view.setUint32(4, 36 + n * channels * 2, true); text(8, 'WAVE');
  text(12, 'fmt '); view.setUint32(16, 16, true); view.setUint16(20, 1, true); view.setUint16(22, channels, true);
  view.setUint32(24, sr, true); view.setUint32(28, sr * channels * 2, true);
  view.setUint16(32, channels * 2, true); view.setUint16(34, 16, true);
  text(36, 'data'); view.setUint32(40, n * channels * 2, true);
  let at = 44;
  for (let i = 0; i < n; i++) {
    for (let c = 0; c < channels; c++) {
      const v = Math.max(-1, Math.min(1, data[c][i] * scale));
      view.setInt16(at, v < 0 ? v * 32768 : v * 32767, true);
      at += 2;
    }
  }
  return new Blob([out], { type: 'audio/wav' });
}
