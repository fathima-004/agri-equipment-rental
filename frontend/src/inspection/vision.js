/** Main-thread side of the inspection: the OpenCV worker client, live quality checks and frame helpers. */

let worker, nextId = 0;
const pending = new Map();

function call(type, payload = {}, transfer = []) {
  worker ??= (() => {
    const w = new Worker(new URL('./opencv.worker.js', import.meta.url), { type: 'module' });
    w.onmessage = ({ data }) => { pending.get(data.id)?.(data); pending.delete(data.id); };
    w.onerror = event => { for (const done of pending.values()) done({ ok: false, error: event.message || 'worker failed' }); pending.clear(); };
    return w;
  })();
  const id = ++nextId;
  return new Promise(resolve => { pending.set(id, resolve); worker.postMessage({ id, type, ...payload }, transfer); });
}

export const vision = {
  warmUp: () => call('init'),
  setReference: image => call('setReference', { image }),
  align: image => call('align', { image }, [image.data.buffer]),
  compare: (checkout, returned, options) => call('compare', { checkout, returned, options }),
};

/** Thresholds for the live checks. The lab page lets you tune them on real shots. */
export const DEFAULT_LIMITS = {
  dark: 55, bright: 215, glare: 0.12, sharp: 60, still: 7, level: 7, pitch: 8, shift: 0.07, size: 0.1, roll: 6,
};

/** Brightness, glare share, sharpness (variance of the Laplacian) and motion of a small RGBA frame. */
export function measure(image, previous) {
  const { data, width: w, height: h } = image;
  const g = new Float32Array(w * h);
  let sum = 0, glare = 0;
  for (let i = 0, p = 0; p < g.length; i += 4, p++) {
    const v = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
    g[p] = v; sum += v; if (v > 250) glare++;
  }
  let lsum = 0, lsq = 0, n = 0;
  for (let y = 1; y < h - 1; y++) {
    for (let x = 1, p = y * w + 1; x < w - 1; x++, p++) {
      const l = 4 * g[p] - g[p - 1] - g[p + 1] - g[p - w] - g[p + w];
      lsum += l; lsq += l * l; n++;
    }
  }
  const mean = lsum / n;
  let motion = 0;
  if (previous && previous.length === g.length) {
    let d = 0;
    for (let p = 0; p < g.length; p += 2) d += Math.abs(g[p] - previous[p]);
    motion = d / (g.length / 2);
  }
  return { gray: g, brightness: sum / g.length, glare: glare / g.length, sharpness: lsq / n - mean * mean, motion };
}

/**
 * Turns measurements into one instruction, most urgent first, or null when the shot is good.
 * tilt: {roll, pitch} in degrees from the phone sensor; align: worker result against the checkout shot.
 */
export function coach(m, limits, { tilt, refTilt, align, needAlign }) {
  if (m.brightness < limits.dark) return 'Too dark. Move into the light or switch on a torch.';
  if (m.brightness > limits.bright || m.glare > limits.glare) return 'Too bright or glare. Step out of direct sun or change angle.';
  if (m.motion > limits.still) return 'Hold still.';
  if (m.sharpness < limits.sharp) return 'Blurry. Hold still, or step back a little so the camera can focus.';
  if (tilt) {
    if (tilt.roll > limits.level) return 'Level the phone: turn it a little anticlockwise.';
    if (tilt.roll < -limits.level) return 'Level the phone: turn it a little clockwise.';
    if (refTilt) {
      if (tilt.pitch - refTilt.pitch > limits.pitch) return 'Point the camera a little higher.';
      if (refTilt.pitch - tilt.pitch > limits.pitch) return 'Point the camera a little lower.';
    }
  }
  if (needAlign) {
    if (!align) return 'Looking for the checkout view…';
    if (!align.ok) return 'Cannot find the checkout view. Match the faint outline on screen.';
    if (align.scale > 1 + limits.size) return 'Step back a little.';
    if (align.scale < 1 - limits.size) return 'Move a little closer.';
    if (align.dx > limits.shift) return 'Move right.';
    if (align.dx < -limits.shift) return 'Move left.';
    if (align.dy > limits.shift) return 'Move down.';
    if (align.dy < -limits.shift) return 'Move up.';
    if (align.angle > limits.roll) return 'Turn the phone a little clockwise.';
    if (align.angle < -limits.roll) return 'Turn the phone a little anticlockwise.';
  }
  return null;
}

/** Draws a source (video, image, canvas) into a new canvas `width` px wide and returns its ImageData. */
export function grab(source, width) {
  const sw = source.videoWidth || source.naturalWidth || source.width;
  const sh = source.videoHeight || source.naturalHeight || source.height;
  const canvas = document.createElement('canvas');
  canvas.width = Math.min(width, sw);
  canvas.height = Math.round((sh / sw) * canvas.width);
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  ctx.drawImage(source, 0, 0, canvas.width, canvas.height);
  return ctx.getImageData(0, 0, canvas.width, canvas.height);
}

export const loadImage = url => new Promise((resolve, reject) => {
  const img = new Image();
  img.onload = () => resolve(img);
  img.onerror = () => reject(new Error('Could not read that image.'));
  img.src = url;
});

/**
 * The sharpest frame of a video file (sampled at 12 points), as a JPEG blob. Lets staff use clips
 * filmed with the phone's own camera app.
 */
export async function sharpestFrame(file) {
  const url = URL.createObjectURL(file);
  const video = document.createElement('video');
  video.muted = true; video.playsInline = true; video.preload = 'auto'; video.src = url;
  try {
    await new Promise((resolve, reject) => { video.onloadeddata = resolve; video.onerror = () => reject(new Error('Could not read that video.')); });
    if (!Number.isFinite(video.duration)) {
      // Clips from MediaRecorder carry no length: seeking far past the end makes the browser work it out.
      await new Promise(resolve => { video.onseeked = resolve; setTimeout(resolve, 3000); video.currentTime = 1e7; });
    }
    const duration = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : 3;
    let best = null, bestScore = -1;
    for (let i = 1; i <= 12; i++) {
      await new Promise(resolve => { video.onseeked = resolve; video.currentTime = (duration * i) / 13; });
      const score = measure(grab(video, 320)).sharpness;
      if (score > bestScore) { bestScore = score; best = frameCanvas(video); }
    }
    return await toJpeg(best);
  } finally { URL.revokeObjectURL(url); }
}

export function frameCanvas(source) {
  const canvas = document.createElement('canvas');
  canvas.width = source.videoWidth || source.naturalWidth || source.width;
  canvas.height = source.videoHeight || source.naturalHeight || source.height;
  canvas.getContext('2d').drawImage(source, 0, 0);
  return canvas;
}

export const toJpeg = canvas => new Promise(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.9));

/** Roll and pitch in degrees from gravity (Android Chrome). Roll 0 = upright, > 0 turned clockwise; pitch > 0 = camera pointing down. */
export function watchTilt(onTilt) {
  const handler = event => {
    const g = event.accelerationIncludingGravity;
    if (!g || g.x == null) return;
    const portrait = (screen.orientation?.angle ?? 0) % 180 === 0;
    const [x, y] = portrait ? [g.x, g.y] : [g.y, -g.x];
    onTilt({
      roll: (Math.atan2(-x, y) * 180) / Math.PI, // > 0: phone turned clockwise
      pitch: (Math.atan2(g.z, Math.hypot(x, y)) * 180) / Math.PI,
    });
  };
  window.addEventListener('devicemotion', handler);
  return () => window.removeEventListener('devicemotion', handler);
}
