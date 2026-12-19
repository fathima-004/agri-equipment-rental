const inr = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });
export const rupees = paise => inr.format(Math.round((paise || 0) / 100));

const clock = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', hour: 'numeric', minute: '2-digit' });
const dayTime = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' });
const dayOnly = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', weekday: 'short', day: 'numeric', month: 'short' });

export const time = iso => clock.format(new Date(iso));
export const when = iso => dayTime.format(new Date(iso));

export function duration(minutes) {
  const m = Math.abs(Math.round(minutes));
  if (m < 60) return `${m} min`;
  const h = Math.floor(m / 60);
  if (h < 48) return m % 60 ? `${h} h ${m % 60} min` : `${h} h`;
  return `${Math.floor(h / 24)} days`;
}

export function ago(iso) {
  return duration((Date.now() - new Date(iso).getTime()) / 60000) + ' ago';
}

/** 'Today', 'Tomorrow' or 'Mon, 22 Dec' for a yyyy-mm-dd booking day. */
export function dayLabel(isoDay) {
  const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
  const tomorrow = new Date(Date.now() + 864e5).toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
  if (isoDay === today) return 'Today';
  if (isoDay === tomorrow) return 'Tomorrow';
  return dayOnly.format(new Date(isoDay + 'T12:00:00+05:30'));
}
