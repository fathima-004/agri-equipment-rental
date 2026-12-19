// node src/inspection/cvCore.test.mjs : checks alignment and compare on a synthetic textured scene.
import { createRequire } from 'node:module';
import { alignLive, compareShots, prepareReference, freeReference } from './cvCore.js';

const require = createRequire(import.meta.url);
const cv = require('@techstark/opencv-js');
if (!cv.Mat) await new Promise(r => { cv.onRuntimeInitialized = r; });

// A deterministic "machine": random blocks and circles on noise.
function scene(w, h, seed) {
  let s = seed;
  const rnd = () => ((s = (s * 1664525 + 1013904223) >>> 0) / 2 ** 32);
  const m = new cv.Mat(h, w, cv.CV_8UC4, new cv.Scalar(120, 110, 100, 255));
  for (let i = 0; i < 160; i++) {
    const color = new cv.Scalar(rnd() * 255, rnd() * 255, rnd() * 255, 255);
    const x = rnd() * w, y = rnd() * h;
    if (i % 2) cv.rectangle(m, new cv.Point(x, y), new cv.Point(x + rnd() * 60, y + rnd() * 60), color, -1);
    else cv.circle(m, new cv.Point(x, y), 4 + rnd() * 20, color, -1);
  }
  return m;
}
const toImage = m => ({ width: m.cols, height: m.rows, data: new Uint8ClampedArray(m.data) });

function transform(src, { dx = 0, dy = 0, scale = 1, angle = 0 }) {
  const c = new cv.Point(src.cols / 2, src.rows / 2);
  const M = cv.getRotationMatrix2D(c, angle, scale);
  M.data64F[2] += dx; M.data64F[5] += dy;
  const out = new cv.Mat();
  cv.warpAffine(src, out, M, new cv.Size(src.cols, src.rows), cv.INTER_LINEAR, cv.BORDER_REPLICATE);
  M.delete();
  return out;
}

let failures = 0;
const check = (name, ok, detail) => { console.log((ok ? 'PASS ' : 'FAIL ') + name, detail ?? ''); if (!ok) failures++; };

const base = scene(640, 480, 7);

// 1. Live coach: view shifted so the checkout centre appears 40 px right, and zoomed in.
const ref = prepareReference(cv, toImage(base));
const moved = transform(base, { dx: 40, dy: -25, scale: 1.2, angle: 0 });
const a = alignLive(cv, ref, toImage(moved));
check('align finds the shot', a.ok, a);
check('align dx > 0 (move right)', a.dx > 0.04, a.dx?.toFixed(3));
check('align dy < 0 (move up)', a.dy < -0.03, a.dy?.toFixed(3));
check('align scale > 1 (step back)', a.scale > 1.12, a.scale?.toFixed(3));
const rolled = transform(base, { angle: -8 }); // getRotationMatrix2D positive = anticlockwise on screen
const r = alignLive(cv, ref, toImage(rolled));
check('align angle ≈ +8 (rolled clockwise)', r.ok && r.angle > 5, r.angle?.toFixed(2));
freeReference(ref);

// 2. Compare: same scene, slightly moved and darker, with a new "crack".
const damaged = base.clone();
cv.line(damaged, new cv.Point(300, 200), new cv.Point(360, 260), new cv.Scalar(20, 20, 20, 255), 5);
const returned = transform(damaged, { dx: 18, dy: 10, scale: 1.05, angle: 3 });
returned.convertTo(returned, -1, 0.85, -10);
const c = compareShots(cv, toImage(base), toImage(returned));
check('compare lines up', c.ok, c.reason);
const hit = c.boxes?.find(b => b.x * 640 < 330 && (b.x + b.w) * 640 > 330 && b.y * 480 < 230 && (b.y + b.h) * 480 > 230);
check('compare boxes the crack', !!hit, JSON.stringify(c.boxes?.slice(0, 3)));
check('compare few false boxes', (c.boxes?.length ?? 99) <= 2, c.boxes?.length);

// 3. Old mark: ignoring that box removes it.
if (hit) {
  const again = compareShots(cv, toImage(base), toImage(returned), { ignore: [hit] });
  check('old mark is masked', again.ok && !again.boxes.some(b => Math.abs(b.x - hit.x) < 0.05 && Math.abs(b.y - hit.y) < 0.05), again.boxes.length);
}

// 4. Clean return: no boxes.
const clean = transform(base, { dx: -12, dy: 6, scale: 0.97, angle: -2 });
const d = compareShots(cv, toImage(base), toImage(clean));
check('clean return has no boxes', d.ok && d.boxes.length === 0, JSON.stringify(d.boxes));

// 5. Unrelated shot fails cleanly.
const other = scene(640, 480, 99);
const e = compareShots(cv, toImage(base), toImage(other));
check('unrelated shot is refused', !e.ok, e.reason);

console.log(failures ? `${failures} failed` : 'all passed');
process.exit(failures ? 1 : 0);
