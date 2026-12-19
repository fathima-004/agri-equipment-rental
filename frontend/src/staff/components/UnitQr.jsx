import { useEffect, useState } from 'react';
import QRCode from 'qrcode';

/** The sticker printed on each unit: a QR holding "DHARTI:<unit>" with the code underneath. */
export function UnitQr({ unit }) {
  const [src, setSrc] = useState('');
  useEffect(() => {
    let active = true;
    QRCode.toDataURL('DHARTI:' + unit, { margin: 1, width: 180, color: { dark: '#302932' } })
      .then(url => { if (active) setSrc(url); });
    return () => { active = false; };
  }, [unit]);
  return <figure className="unit-qr">
    {src && <img src={src} alt={`QR sticker for unit ${unit}`} width="140" height="140"/>}
    <figcaption>DHARTI:{unit}</figcaption>
  </figure>;
}
