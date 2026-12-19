/**
 * Image alignment and checkout/return difference with OpenCV.js. Pure functions over `cv`,
 * so the Web Worker and the Node test share them. Images are ImageData-like {data, width, height} (RGBA).
 * Box coordinates are fractions (0–1) of the checkout image.
 */

const gray = (cv, image) => {
  const rgba = cv.matFromImageData(image);
  const out = new cv.Mat();
  cv.cvtColor(rgba, out, cv.COLOR_RGBA2GRAY);
  rgba.delete();
  return out;
};

/** ORB keypoints and descriptors of a grayscale Mat. Caller deletes both. */
function features(cv, grayMat, count) {
  const orb = new cv.ORB(count);
  const keypoints = new cv.KeyPointVector();
  const descriptors = new cv.Mat();
  const none = new cv.Mat();
  orb.detectAndCompute(grayMat, none, keypoints, descriptors);
  orb.delete(); none.delete();
  return { keypoints, descriptors };
}

function freeFeatures(f) { if (f) { f.keypoints.delete(); f.descriptors.delete(); } }

/**
 * Homography mapping points of `from` onto `to` (3x3 Mat, caller deletes) and its inlier count,
 * or null when the shots share too little.
 */
function homography(cv, from, to, minInliers) {
  if (from.descriptors.rows < 8 || to.descriptors.rows < 8) return null;
  const matcher = new cv.BFMatcher(cv.NORM_HAMMING, false);
  const pairs = new cv.DMatchVectorVector();
  matcher.knnMatch(from.descriptors, to.descriptors, pairs, 2);
  const src = [], dst = [];
  for (let i = 0; i < pairs.size(); i++) {
    const pair = pairs.get(i);
    if (pair.size() >= 2) {
      const a = pair.get(0), b = pair.get(1);
      if (a.distance < 0.78 * b.distance) {
        const p = from.keypoints.get(a.queryIdx).pt, q = to.keypoints.get(a.trainIdx).pt;
        src.push(p.x, p.y); dst.push(q.x, q.y);
      }
    }
    pair.delete();
  }
  pairs.delete(); matcher.delete();
  if (src.length / 2 < minInliers) return null;
  const srcMat = cv.matFromArray(src.length / 2, 1, cv.CV_32FC2, src);
  const dstMat = cv.matFromArray(dst.length / 2, 1, cv.CV_32FC2, dst);
  const mask = new cv.Mat();
  const H = cv.findHomography(srcMat, dstMat, cv.RANSAC, 4, mask);
  const inliers = mask.rows ? cv.countNonZero(mask) : 0;
  srcMat.delete(); dstMat.delete(); mask.delete();
  if (H.empty() || inliers < minInliers) { H.delete(); return null; }
  return { H, inliers };
}

/** Where the reference frame sits in the live frame: shift, size and roll of the mapping ref → live. */
function describe(H, width, height) {
  const h = H.data64F;
  const map = (x, y) => {
    const w = h[6] * x + h[7] * y + h[8];
    return [(h[0] * x + h[1] * y + h[2]) / w, (h[3] * x + h[4] * y + h[5]) / w];
  };
  const [cx, cy] = map(width / 2, height / 2);
  // Size and roll from the mapped frame edges, which is steadier than the raw matrix under perspective.
  const [ax, ay] = map(0, height / 2), [bx, by] = map(width, height / 2);
  const [tx, ty] = map(width / 2, 0), [ux, uy] = map(width / 2, height);
  const scale = Math.sqrt((Math.hypot(bx - ax, by - ay) / width) * (Math.hypot(ux - tx, uy - ty) / height));
  const angle = (Math.atan2(by - ay, bx - ax) * 180) / Math.PI;
  return { dx: (cx - width / 2) / width, dy: (cy - height / 2) / height, scale, angle };
}

/**
 * Live alignment coach. `ref` is from prepareReference; `live` is a small frame.
 * dx > 0: the checkout view sits right of centre in the live frame, so the phone should move right.
 * scale > 1: things look bigger than at checkout, so step back. angle > 0: the view is rolled clockwise.
 */
export function alignLive(cv, ref, live) {
  const g = gray(cv, live);
  const f = features(cv, g, 600);
  const found = homography(cv, ref.features, f, 12);
  g.delete(); freeFeatures(f);
  if (!found) return { ok: false };
  const result = { ok: true, inliers: found.inliers, ...describe(found.H, ref.width, ref.height) };
  found.H.delete();
  return result;
}

export function prepareReference(cv, image) {
  const g = gray(cv, image);
  const f = features(cv, g, 800);
  g.delete();
  return { features: f, width: image.width, height: image.height };
}

export function freeReference(ref) { if (ref) freeFeatures(ref.features); }

export const DEFAULT_COMPARE = { threshold: 38, minArea: 0.0008, grow: 9 };

/**
 * Aligns the return shot onto the checkout shot and boxes what changed.
 * ignore: boxes marked as existing damage, left out of the difference.
 * Returns { ok, boxes, changeScore, inliers, warped } where warped is the aligned return image (RGBA ImageData-like),
 * or { ok:false, reason } when the shots cannot be lined up.
 */
export function compareShots(cv, checkout, returned, { ignore = [], ...options } = {}) {
  const opt = { ...DEFAULT_COMPARE, ...options };
  const W = checkout.width, Hh = checkout.height;
  const mats = [];
  const keep = m => (mats.push(m), m);
  try {
    const refG = keep(gray(cv, checkout));
    const retG = keep(gray(cv, returned));
    const fr = features(cv, refG, 1500), ft = features(cv, retG, 1500);
    const found = homography(cv, ft, fr, 20);
    freeFeatures(fr); freeFeatures(ft);
    if (!found) return { ok: false, reason: 'The two shots could not be lined up. Retake from the same spot, or mark damage by hand.' };
    const H = keep(found.H);
    const size = new cv.Size(W, Hh);

    const warpedG = keep(new cv.Mat());
    cv.warpPerspective(retG, warpedG, H, size, cv.INTER_LINEAR, cv.BORDER_CONSTANT, new cv.Scalar(0));
    const ones = keep(new cv.Mat(retG.rows, retG.cols, cv.CV_8UC1, new cv.Scalar(255)));
    const valid = keep(new cv.Mat());
    cv.warpPerspective(ones, valid, H, size, cv.INTER_NEAREST, cv.BORDER_CONSTANT, new cv.Scalar(0));
    const edge = keep(cv.getStructuringElement(cv.MORPH_RECT, new cv.Size(15, 15)));
    cv.erode(valid, valid, edge);
    for (const box of ignore) {
      const r = new cv.Rect(Math.max(0, Math.round(box.x * W) - 4), Math.max(0, Math.round(box.y * Hh) - 4),
        Math.round(box.w * W) + 8, Math.round(box.h * Hh) + 8);
      r.width = Math.min(r.width, W - r.x); r.height = Math.min(r.height, Hh - r.y);
      if (r.width > 0 && r.height > 0) { const roi = valid.roi(r); roi.setTo(new cv.Scalar(0)); roi.delete(); }
    }
    const validPixels = cv.countNonZero(valid);
    if (validPixels < W * Hh * 0.25) return { ok: false, reason: 'The shots overlap too little. Retake from the same spot as at checkout.' };

    // Even out light: match the return shot's brightness and contrast to checkout over the shared area.
    const blurA = keep(new cv.Mat()), blurB = keep(new cv.Mat());
    cv.GaussianBlur(refG, blurA, new cv.Size(5, 5), 0);
    cv.GaussianBlur(warpedG, blurB, new cv.Size(5, 5), 0);
    const mA = keep(new cv.Mat()), sA = keep(new cv.Mat()), mB = keep(new cv.Mat()), sB = keep(new cv.Mat());
    cv.meanStdDev(blurA, mA, sA, valid);
    cv.meanStdDev(blurB, mB, sB, valid);
    const alpha = sB.data64F[0] > 1 ? sA.data64F[0] / sB.data64F[0] : 1;
    blurB.convertTo(blurB, -1, alpha, mA.data64F[0] - alpha * mB.data64F[0]);

    const diff = keep(new cv.Mat());
    cv.absdiff(blurA, blurB, diff);
    const bin = keep(new cv.Mat());
    cv.threshold(diff, bin, opt.threshold, 255, cv.THRESH_BINARY);
    cv.bitwise_and(bin, valid, bin);
    cv.morphologyEx(bin, bin, cv.MORPH_OPEN, keep(cv.getStructuringElement(cv.MORPH_ELLIPSE, new cv.Size(3, 3))));
    const changed = cv.countNonZero(bin);
    cv.morphologyEx(bin, bin, cv.MORPH_CLOSE, keep(cv.getStructuringElement(cv.MORPH_ELLIPSE, new cv.Size(opt.grow, opt.grow))));

    const contours = keep(new cv.MatVector()), hierarchy = keep(new cv.Mat());
    cv.findContours(bin, contours, hierarchy, cv.RETR_EXTERNAL, cv.CHAIN_APPROX_SIMPLE);
    const boxes = [];
    for (let i = 0; i < contours.size(); i++) {
      const c = contours.get(i);
      const area = cv.contourArea(c);
      if (area >= opt.minArea * W * Hh) {
        const r = cv.boundingRect(c);
        boxes.push({ x: r.x / W, y: r.y / Hh, w: r.width / W, h: r.height / Hh, area: area / (W * Hh) });
      }
      c.delete();
    }
    boxes.sort((a, b) => b.area - a.area);

    const retRgba = keep(cv.matFromImageData(returned));
    const warped = keep(new cv.Mat());
    cv.warpPerspective(retRgba, warped, H, size, cv.INTER_LINEAR, cv.BORDER_CONSTANT, new cv.Scalar(0, 0, 0, 255));
    return {
      ok: true, boxes: boxes.slice(0, 12), inliers: found.inliers,
      changeScore: Math.min(1, changed / Math.max(1, validPixels)),
      warped: { width: W, height: Hh, data: new Uint8ClampedArray(warped.data) },
    };
  } finally {
    for (const m of mats) m.delete();
  }
}
