'use strict';

const MAX_AMOUNT = 999_999_999_999;

function parseNumber(raw, hasUnit) {
  let value = String(raw || '').trim();
  if (!value) return NaN;
  if (hasUnit) {
    if (value.includes(',') && value.includes('.')) value = value.replace(/\./g, '').replace(',', '.');
    else if (value.includes(',')) value = value.replace(',', '.');
    return Number(value);
  }
  if (/^\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?$/.test(value)) return Number(value.replace(/\./g, '').replace(',', '.'));
  if (/^\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?$/.test(value)) return Number(value.replace(/,/g, ''));
  if (/^\d+(?:,\d{1,2})$/.test(value)) return Number(value.replace(',', '.'));
  if (/^\d+(?:\.\d{1,2})$/.test(value)) return Number(value);
  return Number(value.replace(/[.,]/g, ''));
}

function multOf(unit) {
  const u = unit.toLowerCase();
  if (u === 'miliar' || u === 'milyar' || u === 'm') return 1_000_000_000;
  if (u === 'juta' || u === 'jt') return 1_000_000;
  if (u === 'ribu' || u === 'ribuan' || u === 'rb' || u === 'k') return 1_000;
  return 1;
}

function mask(chars, start, end) {
  for (let i = start; i < end && i < chars.length; i += 1) chars[i] = ' ';
}

function extractAmounts(text, { allowSmallBare = false } = {}) {
  const chars = String(text || '').split('');
  const entries = [];
  const add = (start, end, val) => {
    const rounded = Math.round(val);
    if (!Number.isFinite(rounded) || rounded <= 0 || rounded > MAX_AMOUNT) return;
    entries.push({ start, value: rounded });
    mask(chars, start, end);
  };
  let m;
  const compoundRe = /(?:rp\.?\s*|idr\s*)?(\d+(?:[.,]\d+)?)\s*(juta|jt)\s+(\d+(?:[.,]\d+)?)\s*(ribu|rb|k)\b/gi;
  while ((m = compoundRe.exec(chars.join(''))) !== null) {
    add(m.index, m.index + m[0].length, parseNumber(m[1], true) * 1e6 + parseNumber(m[3], true) * 1e3);
  }
  const unitRe = /(?:rp\.?\s*|idr\s*)?(\d+(?:[.,]\d+)?)\s*(miliar|milyar|juta|jt|ribuan|ribu|rb|k)(?![a-z])/gi;
  while ((m = unitRe.exec(chars.join(''))) !== null) {
    add(m.index, m.index + m[0].length, parseNumber(m[1], true) * multOf(m[2]));
  }
  const rpRe = /(?:rp\.?|idr)\s*(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?)/gi;
  while ((m = rpRe.exec(chars.join(''))) !== null) {
    add(m.index, m.index + m[0].length, parseNumber(m[1], false));
  }
  const groupedRe = /(?<![\w.,])(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?)(?![\w.,])/g;
  while ((m = groupedRe.exec(chars.join(''))) !== null) {
    add(m.index, m.index + m[0].length, parseNumber(m[1], false));
  }
  const bareRe = /(?<![\w.,])(\d+)(?![\w.,])/g;
  while ((m = bareRe.exec(chars.join(''))) !== null) {
    const val = Number(m[1]);
    if (allowSmallBare ? val >= 1 : val >= 100) add(m.index, m.index + m[0].length, val);
  }
  const hasNonPositive = /(?:^|\s)-\s*\d/.test(text) || /(?:rp\.?\s*0\b|\b0\s*(?:rb|ribu|jt|juta|k)\b)/i.test(text);
  entries.sort((a, b) => a.start - b.start);
  return { values: entries.map((e) => e.value), hasNonPositive };
}

module.exports = { extractAmounts };
