'use strict';

const rules = {
  income: [
    ['salary', 'Gaji', /\b(gaji|gajian|upah|honor|tunjangan)\b/],
    ['bonus', 'Bonus', /\b(bonus|thr|insentif|komisi|cashback|lembur)\b/],
    ['gift', 'Hadiah', /\b(hadiah|kado|angpao|dikasih|diberi)\b/],
  ],
  expense: [
    ['food', 'Makan', /\b(makan|makanan|minum|sarapan|jajan|kopi|ngopi|nasi|bakso|warteg|gofood)\b/],
    ['transport', 'Transportasi', /\b(bensin|bbm|pertalite|pertamax|solar|ojol|ojek|gojek|grab|taksi|bus|kereta|parkir|tol|ongkir|transportasi)\b/],
    ['bills', 'Tagihan', /\b(tagihan|listrik|pln|pdam|wifi|internet|pulsa|kuota|cicilan|pajak|sewa|kos|iuran|bpjs)\b/],
    ['health', 'Kesehatan', /\b(obat|apotek|dokter|klinik|rumah sakit|vitamin|berobat|kesehatan)\b/],
    ['shopping', 'Belanja', /\b(baju|sepatu|tas|sembako|belanja|hadiah|kado|minimarket|shopee)\b/],
  ],
};

function classify(text) {
  const income = /\b(pemasukan|income|dapat|dapet|dpt|mendapat|menerima|terima|diterima|dikasih|diberi|uang masuk|transfer masuk|jual|jualan|refund)\b|^masuk$/.test(text);
  const expense = /\b(pengeluaran|expense|belanja|beli|membeli|bayar|membayar|keluar|habis|isi ulang|top up|donasi)\b/.test(text);
  const incomeCats = rules.income.filter(([, , re]) => re.test(text));
  let expenseCats = rules.expense.filter(([, , re]) => re.test(text));
  // Kata kerja generik "belanja" tidak mengalahkan tujuan seperti "buat makan".
  if (expenseCats.length > 1 && !rules.expense.at(-1)[2].test(text.replace(/\bbelanja\b/g, ''))) {
    expenseCats = expenseCats.filter(([id]) => id !== 'shopping');
  }
  if ((income && expense) || (!income && !expense && incomeCats.length && expenseCats.length)) {
    return { problem: 'Ini pemasukan atau pengeluaran? Tulis satu transaksi saja.' };
  }
  const type = income ? 'income' : expense ? 'expense' : incomeCats.length ? 'income' : expenseCats.length ? 'expense' : null;
  const matches = type === 'income' ? incomeCats : expenseCats;
  if (matches.length > 1) return { problem: 'Ada beberapa kategori. Sebutkan satu kategori atau tulis satu transaksi per pesan.' };
  return { type, category: matches[0] ?? null };
}

function defaultCategory(type) {
  if (type === 'income') return ['other_income', 'Pemasukan Lainnya'];
  if (type === 'expense') return ['other_expense', 'Lainnya'];
  return null;
}

module.exports = { classify, defaultCategory };
