'use strict';

const WIB = 'Asia/Jakarta';
const isoFormatter = new Intl.DateTimeFormat('sv-SE', { timeZone: WIB });
const labelFormatter = new Intl.DateTimeFormat('id-ID', { dateStyle: 'long', timeZone: WIB });
const months = 'januari februari maret april mei juni juli agustus september oktober november desember'.split(' ');
const aliases = Object.fromEntries(months.flatMap((name, i) => [[name, i + 1], [name.slice(0, 3), i + 1]]));
const named = new RegExp(`\\b(\\d{1,2})\\s+(${Object.keys(aliases).join('|')})(?:\\s+(\\d{4})(?![\\w.,]))?\\b`, 'g');
const relative = /\b(kemarin lusa|kemarin|kemaren|besok|lusa|hari ini|tadi|barusan|sekarang)\b/g;
const shifts = { 'kemarin lusa': -2, kemarin: -1, kemaren: -1, besok: 1, lusa: 2 };

function extractDate(text, now) {
  const today = isoFormatter.format(now);
  const dates = new Set();
  let invalid = false;
  function register(year, month, day) {
    const iso = [year, month, day].map((n, i) => String(n).padStart(i === 0 ? 4 : 2, '0')).join('-');
    const date = new Date(`${iso}T00:00:00Z`);
    if (Number.isNaN(+date) || date.toISOString().slice(0, 10) !== iso) invalid = true;
    else dates.add(iso);
    return ' ';
  }
  const rest = text
    .replace(/\b(\d{4})-(\d{1,2})-(\d{1,2})\b/g, (_, y, m, d) => register(+y, +m, +d))
    .replace(/\b(\d{1,2})([/-])(\d{1,2})\2(\d{4})\b/g, (_, d, sep, m, y) => register(+y, +m, +d))
    .replace(named, (_, d, name, y) => register(+(y ?? today.slice(0, 4)), aliases[name], +d))
    .replace(relative, (_, word) => {
      const date = new Date(`${today}T00:00:00Z`);
      date.setUTCDate(date.getUTCDate() + (shifts[word] ?? 0));
      dates.add(date.toISOString().slice(0, 10));
      return ' ';
    })
    .replace(/\b(?:tanggal\s+\d{1,2}(?!\d|[.,]\d)|\d{1,2}\/\d{1,2}\b)/g, () => {
      invalid = true;
      return ' ';
    })
    .replace(/\b(?:(?:jam|pukul)\s+\d{1,2}(?:[:.]\d{2})?|\d{1,2}:\d{2}|\d{1,2}\.\d{2}(?=\s+wib\b))(?:\s+wib\b)?/g, ' ');
  return {
    rest, dateWib: dates.values().next().value ?? today, dateExplicit: dates.size > 0,
    dateProblem: invalid ? 'Tanggal tidak valid atau belum lengkap. Gunakan DD/MM/YYYY.'
      : dates.size > 1 ? 'Sebutkan satu tanggal saja.' : null,
  };
}

function formatWibDateLabel(iso) {
  return `${labelFormatter.format(new Date(`${iso}T00:00:00Z`))} WIB`;
}

module.exports = { extractDate, formatWibDateLabel, wibDate: (date) => isoFormatter.format(date) };
