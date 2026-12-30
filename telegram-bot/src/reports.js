'use strict';

const { wibDate, formatWibDateLabel } = require('./dates');

const monthLabel = new Intl.DateTimeFormat('id-ID', { month: 'long', year: 'numeric', timeZone: 'Asia/Jakarta' });

function periodBounds(kind, now) {
  if (kind !== 'harian' && kind !== 'bulanan') throw new TypeError('Periode laporan tidak valid.');
  const today = wibDate(now);
  const monthly = kind === 'bulanan';
  const first = monthly ? `${today.slice(0, 7)}-01` : today;
  const start = new Date(`${first}T00:00:00+07:00`);
  // Increment the local calendar date before converting WIB midnight to an instant.
  const next = new Date(`${first}T00:00:00Z`);
  if (monthly) next.setUTCMonth(next.getUTCMonth() + 1);
  else next.setUTCDate(next.getUTCDate() + 1);
  const end = new Date(`${next.toISOString().slice(0, 10)}T00:00:00+07:00`);
  return { start, end, label: monthly ? `${monthLabel.format(start)} WIB` : formatWibDateLabel(today) };
}

function rupiahInteger(value) {
  if (typeof value === 'bigint' || Number.isSafeInteger(value)) return BigInt(value);
  throw new TypeError('Nominal laporan bukan bilangan bulat yang valid.');
}

function androidLong(value) {
  if (BigInt.asIntN(64, value) !== value) throw new RangeError('Saldo laporan di luar rentang Long.');
  return value;
}

function calculateBalance(wallets, transactions) {
  const balances = new Map(wallets.map(({ id, openingBalance }) => [id, rupiahInteger(openingBalance)]));
  const add = (id, delta) => {
    if (!balances.has(id)) throw new TypeError('Sumber dana transaksi tidak ditemukan.');
    balances.set(id, balances.get(id) + delta);
  };
  for (const { type, amount, walletId, destinationWalletId } of transactions) {
    if (!['income', 'expense', 'transfer'].includes(type)) throw new TypeError('Jenis transaksi laporan tidak valid.');
    const value = rupiahInteger(amount);
    add(walletId, type === 'income' ? value : -value);
    if (type === 'transfer' && destinationWalletId !== walletId) add(destinationWalletId, value);
  }
  const rows = wallets.map(({ id, name, active, type }) => ({ name, active, type, balance: androidLong(balances.get(id)) }));
  let cash = 0n;
  let digital = 0n;
  for (const { type, balance } of rows) {
    if (type === 'cash') cash += balance;
    else digital += balance;
  }
  return { cash: androidLong(cash), digital: androidLong(digital), total: androidLong(cash + digital), rows };
}

const builtin = new Map(Object.entries({ food: 'Makan', transport: 'Transportasi', shopping: 'Belanja', bills: 'Tagihan', health: 'Kesehatan', other_expense: 'Lainnya' }));

function calculateCashFlow(transactions, customNames) {
  let income = 0n;
  let expense = 0n;
  let count = 0;
  const grouped = new Map();
  for (const { type, amount, categoryId } of transactions) {
    if (type !== 'income' && type !== 'expense') continue;
    const value = rupiahInteger(amount);
    count += 1;
    if (type === 'income') income += value;
    else {
      expense += value;
      grouped.set(categoryId, (grouped.get(categoryId) ?? 0n) + value);
    }
  }
  const categories = [...grouped].map(([id, amount]) => ({ name: builtin.get(id) ?? customNames.get(id) ?? 'Kategori tidak tersedia', amount }));
  categories.sort((a, b) => a.amount === b.amount ? a.name.localeCompare(b.name, 'id') : a.amount > b.amount ? -1 : 1);
  return { income, expense, difference: income - expense, count, categories };
}

function rupiah(value) {
  return `${value < 0n ? '-' : ''}Rp ${(value < 0n ? -value : value).toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.')}`;
}

function formatReport(kind, report) {
  let lines;
  if (kind === 'saldo') {
    lines = ['Saldo Genggam Dana', '', `Total saldo: ${rupiah(report.total)}`, `Tunai: ${rupiah(report.cash)}`,
      `Digital: ${rupiah(report.digital)}`, '', 'Rincian sumber dana',
      ...report.rows.map(({ name, active, balance }) => `• ${name}${active ? '' : ' (arsip)'}: ${rupiah(balance)}`)];
    if (!report.rows.length) lines.push('Belum ada sumber dana.');
  } else {
    lines = [`Laporan ${kind}`, report.label, '', `Pemasukan: ${rupiah(report.income)}`,
      `Pengeluaran: ${rupiah(report.expense)}`, `Selisih: ${rupiah(report.difference)}`,
      `Jumlah transaksi (tanpa transfer): ${report.count}`, '', 'Kategori pengeluaran',
      ...report.categories.map(({ name, amount }) => `• ${name}: ${rupiah(amount)}`)];
    if (!report.categories.length) lines.push('Belum ada pengeluaran.');
  }
  const pages = [];
  let page = '';
  for (const line of lines) {
    if (page.length + line.length + 1 > 4000) {
      pages.push(page);
      page = `${lines[0]} (lanjutan)`;
    }
    page += page ? `\n${line}` : line;
  }
  return [...pages, page];
}

module.exports = { periodBounds, calculateBalance, calculateCashFlow, formatReport };
