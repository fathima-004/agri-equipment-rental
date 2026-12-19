import { useEffect, useRef, useState } from 'react';
import { grab, loadImage, vision } from './vision';

const WIDTH = 640;

function draw(canvas, image, boxes, decisions) {
  if (!canvas || !image) return;
  canvas.width = image.width; canvas.height = image.height;
  const ctx = canvas.getContext('2d');
  ctx.putImageData(new ImageData(new Uint8ClampedArray(image.data), image.width, image.height), 0, 0);
  boxes.forEach((b, i) => {
    const state = decisions[i];
    ctx.strokeStyle = state === 'confirmed' ? '#d92d20' : b.manual ? '#f79009' : '#ff3b30';
    ctx.lineWidth = state === 'confirmed' ? 4 : 3;
    ctx.setLineDash(state ? [] : [8, 5]);
    ctx.strokeRect(b.x * image.width, b.y * image.height, b.w * image.width, b.h * image.height);
    ctx.setLineDash([]);
    ctx.fillStyle = ctx.strokeStyle;
    ctx.fillRect(b.x * image.width, b.y * image.height - 22, 24, 22);
    ctx.fillStyle = '#fff'; ctx.font = 'bold 15px system-ui';
    ctx.fillText(String(i + 1), b.x * image.width + 7, b.y * image.height - 6);
  });
}

/**
 * Checkout and return shots side by side, the return one lined up onto checkout, with red boxes where they differ.
 * Staff decide per box: Confirm damage, Old mark (ignored from now on, via onIgnore) or Retake.
 * When alignment fails, or to add something the boxes missed, staff drag on the checkout shot to mark by hand.
 * onDecided({changeScore, boxes:[...with decision]}) reports the current state.
 */
export function CompareView({ checkoutUrl, returnUrl, ignore = [], options, onIgnore, onRetake, onDecided, auto = false }) {
  const left = useRef(null), right = useRef(null);
  const [images, setImages] = useState(null);
  const [result, setResult] = useState(null);
  const [manual, setManual] = useState([]);
  const [decisions, setDecisions] = useState({});
  const [drag, setDrag] = useState(null);
  const [busy, setBusy] = useState(true);

  useEffect(() => {
    let gone = false;
    setBusy(true); setResult(null); setDecisions({});
    (async () => {
      const [a, b] = await Promise.all([loadImage(checkoutUrl), loadImage(returnUrl)]);
      const checkout = grab(a, WIDTH), returned = grab(b, WIDTH);
      const r = await vision.compare(checkout, returned, { ...options, ignore });
      if (gone) return;
      setImages({ checkout, warped: r.ok ? r.warped : returned });
      setResult(r); setBusy(false);
      // auto: the app decides first. Every change it finds is taken as damage until staff mark it as an old mark.
      if (auto && r.ok) setDecisions(Object.fromEntries(r.boxes.map((_, i) => [i, 'confirmed'])));
    })().catch(error => { if (!gone) { setResult({ ok: false, reason: error.message }); setBusy(false); } });
    return () => { gone = true; };
  }, [checkoutUrl, returnUrl, JSON.stringify(ignore), JSON.stringify(options)]);

  const boxes = [...(result?.ok ? result.boxes : []), ...manual];
  const all = drag ? [...boxes, drag] : boxes;
  useEffect(() => {
    draw(left.current, images?.checkout, all, decisions);
    draw(right.current, images?.warped, all, decisions);
  });
  useEffect(() => {
    if (result) onDecided?.({ changeScore: result.ok ? result.changeScore : null, boxes: boxes.map((b, i) => ({ ...b, decision: decisions[i] ?? 'open' })) });
  }, [result, manual, decisions]);

  const point = event => {
    const r = event.currentTarget.getBoundingClientRect();
    return { x: Math.min(1, Math.max(0, (event.clientX - r.left) / r.width)), y: Math.min(1, Math.max(0, (event.clientY - r.top) / r.height)) };
  };
  const down = event => { event.currentTarget.setPointerCapture(event.pointerId); const p = point(event); setDrag({ x0: p.x, y0: p.y, x: p.x, y: p.y, w: 0, h: 0, manual: true }); };
  const move = event => { if (!drag) return; const p = point(event); setDrag({ ...drag, x: Math.min(drag.x0, p.x), y: Math.min(drag.y0, p.y), w: Math.abs(p.x - drag.x0), h: Math.abs(p.y - drag.y0) }); };
  const up = () => {
    if (drag && drag.w > 0.02 && drag.h > 0.02) {
      const { x, y, w, h } = drag;
      setManual(m => [...m, { x, y, w, h, manual: true }]);
      setDecisions(d => ({ ...d, [boxes.length]: 'confirmed' }));
    }
    setDrag(null);
  };

  const decide = (i, value) => setDecisions(d => ({ ...d, [i]: value }));
  const oldMark = (i, box) => {
    if (box.manual) { setManual(m => m.filter(x => x !== box)); return; }
    onIgnore?.({ x: box.x, y: box.y, w: box.w, h: box.h });
  };

  const suspected = result?.ok ? result.boxes.length : 0;
  const verdict = !busy && result?.ok && auto && <div className={'ai-verdict ' + (suspected ? 'bad' : 'good')} role="status">
    {suspected ? `AI verdict: new damage in ${suspected} area${suspected > 1 ? 's' : ''}. Marked as damage; change any that is an old mark.`
      : 'AI verdict: passed. No new damage against the checkout shot.'}
  </div>;
  return <div className="compare-view">
    {verdict}
    <div className="compare-summary" role="status">
      {busy ? 'Lining up the shots…'
        : !result.ok ? <span className="text-bad">{result.reason ?? result.error}</span>
        : suspected ? <span className="text-bad"><strong>{suspected} suspected change{suspected > 1 ? 's' : ''}</strong> · {(result.changeScore * 100).toFixed(1)}% of the view differs</span>
        : <span className="check-ok"><strong>No change found</strong> · {(result.changeScore * 100).toFixed(1)}% differs ({result.inliers} matched points)</span>}
    </div>
    <div className="compare-pair">
      <figure><figcaption>Checkout{images ? ' · drag to mark damage by hand' : ''}</figcaption>
        <canvas ref={left} className="compare-canvas" onPointerDown={down} onPointerMove={move} onPointerUp={up} onPointerCancel={() => setDrag(null)}/></figure>
      <figure><figcaption>Return{result?.ok ? ', lined up' : ''}</figcaption>
        <canvas ref={right} className="compare-canvas"/></figure>
    </div>
    {boxes.length > 0 && <ol className="compare-boxes">
      {boxes.map((box, i) => <li key={i} className={decisions[i] ? 'decided ' + decisions[i] : ''}>
        <span className="box-label">{box.manual ? 'Marked by hand' : `Change, ${(box.area * 100).toFixed(1)}% of view`}</span>
        <span className="box-actions">
          <button type="button" className={'button small ' + (decisions[i] === 'confirmed' ? 'primary' : 'secondary')} onClick={() => decide(i, 'confirmed')}>Confirm damage</button>
          <button type="button" className="button small secondary" onClick={() => oldMark(i, box)}>{box.manual ? 'Remove' : 'Old mark'}</button>
          {onRetake && <button type="button" className="button small secondary" onClick={onRetake}>Retake</button>}
        </span>
      </li>)}
    </ol>}
    {!busy && boxes.length === 0 && onRetake && !result?.ok && <button type="button" className="button secondary" onClick={onRetake}>Retake return shot</button>}
    <p className="app-muted compare-note">Nothing is charged automatically. Old marks are left out of future comparisons for this view.</p>
  </div>;
}
