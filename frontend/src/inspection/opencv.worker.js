// OpenCV.js runs here so the camera preview never stalls. Messages: {id, type, ...} → {id, ok, ...}.
import cvModule from '@techstark/opencv-js';
import { alignLive, compareShots, freeReference, prepareReference } from './cvCore.js';

let cv, ready;
function load() {
  // Bundlers may hand us a copy of the Emscripten module, so hooks set on it never fire. Its own `then`
  // calls back with the real module once ready. Never resolve a promise with the module itself:
  // it is thenable, so that would loop forever.
  ready ??= new Promise((resolve, reject) => {
    const m = cvModule?.default ?? cvModule;
    if (m.Mat) { cv = m; resolve(); }
    else if (typeof m.then === 'function') m.then(real => { cv = real; resolve(); });
    else reject(new Error('OpenCV did not load'));
  });
  return ready;
}

let reference = null;

self.onmessage = async ({ data }) => {
  const { id, type } = data;
  try {
    await load();
    let result;
    if (type === 'init') result = { ok: true };
    else if (type === 'setReference') {
      freeReference(reference);
      reference = data.image ? prepareReference(cv, data.image) : null;
      result = { ok: true };
    } else if (type === 'align') {
      result = reference ? alignLive(cv, reference, data.image) : { ok: false };
    } else if (type === 'compare') {
      result = compareShots(cv, data.checkout, data.returned, data.options);
    } else throw new Error('unknown message ' + type);
    const transfer = result.warped ? [result.warped.data.buffer] : [];
    self.postMessage({ id, ...result }, transfer);
  } catch (error) {
    self.postMessage({ id, ok: false, error: String(error?.message ?? error) });
  }
};
