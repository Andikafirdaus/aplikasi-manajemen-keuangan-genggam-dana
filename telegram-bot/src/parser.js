'use strict';

const { extractDate, formatWibDateLabel } = require('./dates');
const { extractAmounts } = require('./amounts');
const { classify, defaultCategory } = require('./categories');

function formatRupiah(amount) {
  if (typeof amount !== 'bigint' && !Number.isFinite(amount)) return '-';
  const integer = typeof amount === 'bigint' ? amount : Math.trunc(amount);
  return `Rp ${integer.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.')}`;
}

function buildPrompt(missing, reasons) {
  if (reasons.length > 0) return reasons.join('\n');
  const lines = [];
  if (missing.includes('type')) lines.push('• Ini pemasukan atau pengeluaran?');
  if (missing.includes('amount')) lines.push('• Berapa nominalnya? (contoh: 10rb, 25 ribu, Rp 50.000)');
  return `Informasi transaksi belum lengkap:\n${lines.join('\n')}\n\nBalas detail yang kurang, atau ketik /batal.`;
}

function parseTransactionMessage(rawText, { now = new Date(), baseDraft = null } = {}) {
  const text = typeof rawText === 'string' ? rawText.replace(/\s+/g, ' ').trim() : '';
  const dateInfo = extractDate(text.toLowerCase(), now);

  if (!text) {
    return {
      status: 'incomplete',
      type: baseDraft?.type ?? null,
      amount: baseDraft?.amount ?? null,
      categoryId: baseDraft?.categoryId ?? null,
      categoryLabel: baseDraft?.categoryLabel ?? null,
      categoryInferred: Boolean(baseDraft?.categoryInferred),
      dateWib: dateInfo.dateWib,
      dateLabel: formatWibDateLabel(dateInfo.dateWib),
      dateExplicit: false,
      note: '',
      missing: ['type', 'amount'],
      reasons: ['Pesan kosong.'],
      prompt: 'Tulis transaksi terlebih dahulu. Contoh: "Beli bensin 25 ribu".',
    };
  }

  const allowSmallBare = Boolean(baseDraft && !baseDraft.amount && /^\d+$/.test(text));
  const amountInfo = extractAmounts(dateInfo.rest, { allowSmallBare });
  const cls = classify(text.toLowerCase());

  const reasons = [];
  let status = 'ready';

  if (dateInfo.dateProblem) {
    status = 'ambiguous';
    reasons.push(dateInfo.dateProblem);
  }
  if (amountInfo.hasNonPositive) {
    status = 'ambiguous';
    reasons.push('Nominal harus berupa angka positif lebih dari 0.');
  }
  if (amountInfo.values.length > 1) {
    status = 'ambiguous';
    reasons.push(`Ditemukan lebih dari satu nominal (${amountInfo.values.map(formatRupiah).join(', ')}). Kirim satu transaksi per pesan.`);
  }
  if (cls.problem) {
    status = 'ambiguous';
    reasons.push(cls.problem);
  }

  const type = cls.type ?? baseDraft?.type ?? null;
  let categoryId = cls.category?.[0] ?? null;
  let categoryLabel = cls.category?.[1] ?? null;
  let categoryInferred = Boolean(cls.category);

  if (!categoryId && baseDraft?.categoryId && (!cls.type || cls.type === baseDraft.type)) {
    categoryId = baseDraft.categoryId;
    categoryLabel = baseDraft.categoryLabel;
    categoryInferred = Boolean(baseDraft.categoryInferred);
  }
  if (!categoryId && type) {
    [categoryId, categoryLabel] = defaultCategory(type);
    categoryInferred = false;
  }

  const amount =
    amountInfo.values.length === 1
      ? amountInfo.values[0]
      : amountInfo.values.length === 0
      ? baseDraft?.amount ?? null
      : null;

  const dateWib = dateInfo.dateExplicit
    ? dateInfo.dateWib
    : baseDraft?.dateExplicit
    ? baseDraft.dateWib
    : dateInfo.dateWib;
  const dateExplicit = dateInfo.dateExplicit || Boolean(baseDraft?.dateExplicit);

  const missing = [];
  if (status !== 'ambiguous') {
    if (!type) missing.push('type');
    if (!amount) missing.push('amount');
    if (missing.length > 0) status = 'incomplete';
  }

  return {
    status,
    type,
    amount,
    categoryId,
    categoryLabel,
    categoryInferred,
    dateWib,
    dateLabel: formatWibDateLabel(dateWib),
    dateExplicit,
    note: (baseDraft?.note ? `${baseDraft.note}; ${text}` : text).slice(0, 200),
    missing,
    reasons,
    prompt: status === 'ready' ? null : buildPrompt(missing, reasons),
  };
}

module.exports = { formatRupiah, parseTransactionMessage };
