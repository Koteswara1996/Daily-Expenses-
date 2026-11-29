/* Daily Expenses — a local-first tracker for expenses, income and bills.
 * All data lives in localStorage under STORAGE_KEY. */
(() => {
  'use strict';

  const STORAGE_KEY = 'daily-expenses:v1';

  const DEFAULT_STATE = {
    currency: '₹',
    categories: {
      expense: ['Food', 'Groceries', 'Transport', 'Fuel', 'Rent', 'Utilities', 'Phone & Internet',
        'Shopping', 'Health', 'Education', 'Entertainment', 'Subscriptions', 'Insurance', 'EMI / Loan', 'Other'],
      income: ['Salary', 'Business', 'Freelance', 'Interest', 'Gift', 'Refund', 'Other'],
    },
    transactions: [], // {id, type, amount, category, date, method, note, billId?}
    bills: [],        // {id, name, amount, category, due, frequency, note, active}
    billPayments: [], // {id, billId, billName, amount, paidOn, dueDate, txId}
  };

  // ---------- state ----------
  let state = load();

  function load() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) return normalize(JSON.parse(raw));
    } catch (e) { console.warn('Could not load saved data', e); }
    return structuredClone(DEFAULT_STATE);
  }
  function normalize(s) {
    const d = structuredClone(DEFAULT_STATE);
    return {
      currency: typeof s.currency === 'string' ? s.currency : d.currency,
      categories: {
        expense: Array.isArray(s.categories?.expense) ? s.categories.expense : d.categories.expense,
        income: Array.isArray(s.categories?.income) ? s.categories.income : d.categories.income,
      },
      transactions: Array.isArray(s.transactions) ? s.transactions : [],
      bills: Array.isArray(s.bills) ? s.bills : [],
      billPayments: Array.isArray(s.billPayments) ? s.billPayments : [],
    };
  }
  function save() {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); }
    catch (e) { alert('Could not save data: ' + e.message); }
  }

  // ---------- helpers ----------
  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
  const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
  const pad = (n) => String(n).padStart(2, '0');
  const isoDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const today = () => isoDate(new Date());
  const monthOf = (iso) => iso.slice(0, 7);
  const parseDate = (iso) => { const [y, m, d] = iso.split('-').map(Number); return new Date(y, m - 1, d); };
  const daysBetween = (a, b) => Math.round((parseDate(b) - parseDate(a)) / 86400000);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmtNum = new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const money = (n) => (n < 0 ? '−' : '') + state.currency + fmtNum.format(Math.abs(n));
  const fmtDate = (iso) => parseDate(iso).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
  const fmtMonth = (ym) => parseDate(ym + '-01').toLocaleDateString(undefined, { month: 'short', year: '2-digit' });
  const shiftMonth = (ym, delta) => { const d = parseDate(ym + '-01'); d.setMonth(d.getMonth() + delta); return isoDate(d).slice(0, 7); };

  function addPeriod(iso, freq) {
    const d = parseDate(iso);
    const day = d.getDate();
    const addMonths = (n) => {
      d.setDate(1);
      d.setMonth(d.getMonth() + n);
      const last = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
      d.setDate(Math.min(day, last)); // keep e.g. the 31st clamped to month end
    };
    switch (freq) {
      case 'weekly': d.setDate(d.getDate() + 7); break;
      case 'monthly': addMonths(1); break;
      case 'quarterly': addMonths(3); break;
      case 'yearly': addMonths(12); break;
      default: return null;
    }
    return isoDate(d);
  }

  const FREQ_LABEL = { once: 'One-time', weekly: 'Weekly', monthly: 'Monthly', quarterly: 'Quarterly', yearly: 'Yearly' };

  function billStatus(bill) {
    if (!bill.active) return { cls: 'paid', text: 'Paid' };
    const diff = daysBetween(today(), bill.due);
    if (diff < 0) return { cls: 'overdue', text: `Overdue ${-diff}d` };
    if (diff === 0) return { cls: 'overdue', text: 'Due today' };
    if (diff <= 7) return { cls: 'soon', text: `Due in ${diff}d` };
    return { cls: 'ok', text: `In ${diff}d` };
  }

  // ---------- navigation ----------
  function showView(name) {
    $$('.tab').forEach((t) => t.classList.toggle('active', t.dataset.view === name));
    $$('.view').forEach((v) => v.classList.toggle('active', v.id === 'view-' + name));
    render();
  }
  $$('.tab').forEach((t) => t.addEventListener('click', () => showView(t.dataset.view)));

  // ---------- dashboard ----------
  const dashMonth = $('#dash-month');
  dashMonth.value = today().slice(0, 7);
  dashMonth.addEventListener('change', render);
  $('#prev-month').addEventListener('click', () => { dashMonth.value = shiftMonth(dashMonth.value, -1); render(); });
  $('#next-month').addEventListener('click', () => { dashMonth.value = shiftMonth(dashMonth.value, 1); render(); });

  function totals(txs) {
    let income = 0, expense = 0;
    for (const t of txs) t.type === 'income' ? (income += t.amount) : (expense += t.amount);
    return { income, expense, net: income - expense };
  }

  function renderDashboard() {
    const ym = dashMonth.value || today().slice(0, 7);
    const monthTx = state.transactions.filter((t) => monthOf(t.date) === ym);
    const tot = totals(monthTx);
    $('#stat-income').textContent = money(tot.income);
    $('#stat-expense').textContent = money(tot.expense);
    const net = $('#stat-net');
    net.textContent = money(tot.net);
    net.className = 'value ' + (tot.net >= 0 ? 'income' : 'expense');
    const unpaid = state.bills.filter((b) => b.active && monthOf(b.due) <= ym);
    $('#stat-bills').textContent = money(unpaid.reduce((s, b) => s + b.amount, 0));

    // category bars
    const byCat = {};
    monthTx.filter((t) => t.type === 'expense').forEach((t) => { byCat[t.category] = (byCat[t.category] || 0) + t.amount; });
    const cats = Object.entries(byCat).sort((a, b) => b[1] - a[1]);
    const max = cats[0]?.[1] || 1;
    $('#cat-chart').innerHTML = cats.length
      ? cats.map(([c, v]) => `<div class="bar-row"><span title="${esc(c)}">${esc(c)}</span>
          <div class="track"><div class="fill" style="width:${(v / max) * 100}%"></div></div>
          <span class="num">${money(v)} <span class="muted">(${Math.round((v / tot.expense) * 100)}%)</span></span></div>`).join('')
      : '<div class="empty">No expenses this month.</div>';

    // upcoming bills (next 30 days + overdue)
    const upcoming = state.bills.filter((b) => b.active && daysBetween(today(), b.due) <= 30)
      .sort((a, b) => a.due.localeCompare(b.due));
    $('#upcoming-bills').innerHTML = upcoming.length
      ? upcoming.map((b) => { const s = billStatus(b); return `<li>
          <div class="grow"><div>${esc(b.name)}</div><div class="sub">${fmtDate(b.due)} · ${money(b.amount)}</div></div>
          <span class="badge ${s.cls}">${s.text}</span>
          <button class="btn small" data-pay="${b.id}">Pay</button></li>`; }).join('')
      : '<li class="empty">No bills due in the next 30 days.</li>';

    renderTrend(ym);

    const recent = [...state.transactions].sort(sortTx).slice(0, 6);
    $('#recent-tx').innerHTML = recent.length
      ? recent.map((t) => `<tr><td>${fmtDate(t.date)}</td><td>${esc(t.category)}${t.note ? ` <span class="muted">· ${esc(t.note)}</span>` : ''}</td>
          <td class="num ${t.type}">${t.type === 'income' ? '+' : '−'}${money(t.amount)}</td></tr>`).join('')
      : '<tr><td class="empty">No transactions yet. Add your first one with “+ Expense”.</td></tr>';
  }

  function renderTrend(endYm) {
    const months = Array.from({ length: 6 }, (_, i) => shiftMonth(endYm, i - 5));
    const data = months.map((m) => totals(state.transactions.filter((t) => monthOf(t.date) === m)));
    const max = Math.max(1, ...data.flatMap((d) => [d.income, d.expense]));
    const W = Math.max(280, $('#trend-chart').clientWidth || 600), H = 200, padB = 22, padT = 10, gw = W / 6, bw = Math.min(28, gw / 3);
    const h = (v) => (v / max) * (H - padB - padT);
    let svg = `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Income and expenses for the last 6 months">`;
    data.forEach((d, i) => {
      const cx = gw * i + gw / 2;
      svg += `<rect x="${cx - bw - 2}" y="${H - padB - h(d.income)}" width="${bw}" height="${h(d.income)}" rx="3" fill="var(--income)"><title>Income ${money(d.income)}</title></rect>`;
      svg += `<rect x="${cx + 2}" y="${H - padB - h(d.expense)}" width="${bw}" height="${h(d.expense)}" rx="3" fill="var(--expense)"><title>Expenses ${money(d.expense)}</title></rect>`;
      svg += `<text x="${cx}" y="${H - 6}" text-anchor="middle">${fmtMonth(months[i])}</text>`;
    });
    svg += `<line x1="0" x2="${W}" y1="${H - padB}" y2="${H - padB}" stroke="var(--border)"/></svg>`;
    svg += `<div class="legend"><span><i style="background:var(--income)"></i>Income</span><span><i style="background:var(--expense)"></i>Expenses</span></div>`;
    $('#trend-chart').innerHTML = svg;
  }

  // ---------- transactions ----------
  const sortTx = (a, b) => b.date.localeCompare(a.date) || (b.created || 0) - (a.created || 0);
  const fSearch = $('#f-search'), fType = $('#f-type'), fCat = $('#f-category'), fMonth = $('#f-month');
  [fSearch, fType, fCat, fMonth].forEach((el) => el.addEventListener('input', renderTransactions));
  $('#f-clear').addEventListener('click', () => { fSearch.value = fType.value = fCat.value = fMonth.value = ''; renderTransactions(); });

  function renderTransactions() {
    const allCats = [...new Set([...state.categories.expense, ...state.categories.income, ...state.transactions.map((t) => t.category)])].sort();
    const cur = fCat.value;
    fCat.innerHTML = '<option value="">All categories</option>' + allCats.map((c) => `<option ${c === cur ? 'selected' : ''}>${esc(c)}</option>`).join('');

    const q = fSearch.value.trim().toLowerCase();
    const rows = state.transactions.filter((t) =>
      (!fType.value || t.type === fType.value) &&
      (!fCat.value || t.category === fCat.value) &&
      (!fMonth.value || monthOf(t.date) === fMonth.value) &&
      (!q || (t.note || '').toLowerCase().includes(q) || t.category.toLowerCase().includes(q))
    ).sort(sortTx);

    const tot = totals(rows);
    $('#tx-summary').innerHTML = `${rows.length} transaction${rows.length === 1 ? '' : 's'} · Income <b class="income">${money(tot.income)}</b> · Expenses <b class="expense">${money(tot.expense)}</b> · Net <b>${money(tot.net)}</b>`;
    $('#tx-body').innerHTML = rows.length
      ? rows.map((t) => `<tr>
          <td>${fmtDate(t.date)}</td>
          <td>${esc(t.category)}${t.billId ? ' <span class="badge ok">bill</span>' : ''}</td>
          <td>${esc(t.note)}</td>
          <td class="hide-sm">${esc(t.method)}</td>
          <td class="num ${t.type}">${t.type === 'income' ? '+' : '−'}${money(t.amount)}</td>
          <td class="row-actions"><button data-edit-tx="${t.id}" title="Edit">Edit</button><button data-del-tx="${t.id}" title="Delete">Delete</button></td>
        </tr>`).join('')
      : '<tr><td colspan="6" class="empty">No matching transactions.</td></tr>';
  }

  // ---------- transaction dialog ----------
  const txDialog = $('#tx-dialog'), txForm = $('#tx-form');
  let editingTxId = null;

  function fillCategorySelect(select, type, selected) {
    const list = [...state.categories[type]];
    if (selected && !list.includes(selected)) list.push(selected);
    select.innerHTML = list.map((c) => `<option ${c === selected ? 'selected' : ''}>${esc(c)}</option>`).join('');
  }

  function openTx(type = 'expense', tx = null) {
    editingTxId = tx?.id || null;
    $('#tx-title').textContent = tx ? 'Edit transaction' : (type === 'income' ? 'Add income' : 'Add expense');
    const t = tx?.type || type;
    txForm.type.value = t;
    txForm.amount.value = tx?.amount ?? '';
    fillCategorySelect(txForm.category, t, tx?.category);
    txForm.date.value = tx?.date || today();
    txForm.method.value = tx?.method || 'UPI';
    txForm.note.value = tx?.note || '';
    txDialog.showModal();
    txForm.amount.focus();
  }
  $$('input[name="type"]', txForm).forEach((r) => r.addEventListener('change', () => fillCategorySelect(txForm.category, txForm.type.value)));

  txForm.addEventListener('submit', (e) => {
    e.preventDefault();
    const amount = Math.round(parseFloat(txForm.amount.value) * 100) / 100;
    if (!(amount > 0)) return;
    const data = { type: txForm.type.value, amount, category: txForm.category.value, date: txForm.date.value, method: txForm.method.value, note: txForm.note.value.trim() };
    if (editingTxId) {
      const t = state.transactions.find((x) => x.id === editingTxId);
      Object.assign(t, data);
      const p = state.billPayments.find((x) => x.txId === t.id);
      if (p) { p.amount = t.amount; p.paidOn = t.date; }
    } else {
      state.transactions.push({ id: uid(), created: Date.now(), ...data });
    }
    save();
    txDialog.close();
    render();
  });

  // ---------- bills ----------
  function renderBills() {
    const bills = [...state.bills].sort((a, b) => (b.active - a.active) || a.due.localeCompare(b.due));
    $('#bill-body').innerHTML = bills.length
      ? bills.map((b) => { const s = billStatus(b); return `<tr>
          <td>${esc(b.name)}${b.note ? `<div class="muted" style="font-size:.82rem">${esc(b.note)}</div>` : ''}</td>
          <td>${esc(b.category)}</td>
          <td>${FREQ_LABEL[b.frequency] || b.frequency}</td>
          <td>${b.active ? fmtDate(b.due) : '—'}</td>
          <td><span class="badge ${s.cls}">${s.text}</span></td>
          <td class="num">${money(b.amount)}</td>
          <td class="row-actions">${b.active ? `<button class="btn small" data-pay="${b.id}">Mark paid</button>` : ''}
            <button data-edit-bill="${b.id}">Edit</button><button data-del-bill="${b.id}">Delete</button></td>
        </tr>`; }).join('')
      : '<tr><td colspan="7" class="empty">No bills yet. Add rent, electricity, phone, subscriptions, EMIs…</td></tr>';

    const hist = [...state.billPayments].sort((a, b) => b.paidOn.localeCompare(a.paidOn)).slice(0, 50);
    $('#bill-history').innerHTML = hist.length
      ? hist.map((p) => `<tr><td>${fmtDate(p.paidOn)}</td><td>${esc(p.billName)}</td><td>${fmtDate(p.dueDate)}</td><td class="num">${money(p.amount)}</td></tr>`).join('')
      : '<tr><td colspan="4" class="empty">No bill payments recorded yet.</td></tr>';
  }

  const billDialog = $('#bill-dialog'), billForm = $('#bill-form');
  let editingBillId = null;
  function openBill(bill = null) {
    editingBillId = bill?.id || null;
    $('#bill-title').textContent = bill ? 'Edit bill' : 'Add bill';
    billForm.name.value = bill?.name || '';
    billForm.amount.value = bill?.amount ?? '';
    fillCategorySelect(billForm.category, 'expense', bill?.category || 'Utilities');
    billForm.due.value = bill?.due || today();
    billForm.frequency.value = bill?.frequency || 'monthly';
    billForm.note.value = bill?.note || '';
    billDialog.showModal();
    billForm.name.focus();
  }
  $('#add-bill').addEventListener('click', () => openBill());

  billForm.addEventListener('submit', (e) => {
    e.preventDefault();
    const amount = Math.round(parseFloat(billForm.amount.value) * 100) / 100;
    if (!(amount > 0)) return;
    const data = { name: billForm.name.value.trim(), amount, category: billForm.category.value, due: billForm.due.value, frequency: billForm.frequency.value, note: billForm.note.value.trim() };
    if (editingBillId) Object.assign(state.bills.find((b) => b.id === editingBillId), data, { active: true });
    else state.bills.push({ id: uid(), active: true, ...data });
    save();
    billDialog.close();
    render();
  });

  function payBill(id) {
    const b = state.bills.find((x) => x.id === id);
    if (!b || !b.active) return;
    const input = prompt(`Record payment for "${b.name}" (due ${fmtDate(b.due)}).\nAmount paid:`, b.amount);
    if (input === null) return;
    const amount = Math.round(parseFloat(input) * 100) / 100;
    if (!(amount > 0)) { alert('Please enter a valid amount.'); return; }
    const tx = { id: uid(), created: Date.now(), type: 'expense', amount, category: b.category, date: today(), method: 'Bank transfer', note: `Bill: ${b.name}`, billId: b.id };
    state.transactions.push(tx);
    state.billPayments.push({ id: uid(), billId: b.id, billName: b.name, amount, paidOn: tx.date, dueDate: b.due, txId: tx.id });
    const next = addPeriod(b.due, b.frequency);
    if (next) b.due = next; else b.active = false;
    save();
    render();
  }

  // ---------- settings ----------
  const currencyInput = $('#set-currency');
  currencyInput.addEventListener('change', () => { state.currency = currencyInput.value.trim(); save(); render(); });

  function renderSettings() {
    currencyInput.value = state.currency;
    for (const type of ['expense', 'income']) {
      $('#cats-' + type).innerHTML = state.categories[type].map((c, i) =>
        `<span class="chip">${esc(c)}<button data-del-cat="${type}:${i}" aria-label="Remove ${esc(c)}">×</button></span>`).join('');
    }
  }
  $$('.inline-form').forEach((f) => f.addEventListener('submit', (e) => {
    e.preventDefault();
    const type = f.dataset.catType, input = $('input', f), name = input.value.trim();
    if (name && !state.categories[type].includes(name)) { state.categories[type].push(name); save(); }
    input.value = '';
    renderSettings();
  }));

  function download(filename, content, mime) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([content], { type: mime }));
    a.download = filename;
    a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  }
  $('#export-csv').addEventListener('click', () => {
    const q = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`;
    const lines = [['Date', 'Type', 'Category', 'Amount', 'Method', 'Note'].join(',')];
    [...state.transactions].sort(sortTx).reverse().forEach((t) =>
      lines.push([t.date, t.type, q(t.category), t.amount.toFixed(2), q(t.method), q(t.note)].join(',')));
    download(`transactions-${today()}.csv`, '﻿' + lines.join('\r\n'), 'text/csv');
  });
  $('#export-json').addEventListener('click', () => download(`daily-expenses-backup-${today()}.json`, JSON.stringify(state, null, 2), 'application/json'));
  $('#import-json').addEventListener('change', async (e) => {
    const file = e.target.files[0];
    e.target.value = '';
    if (!file) return;
    try {
      const data = normalize(JSON.parse(await file.text()));
      if (!confirm(`Replace current data with this backup?\n${data.transactions.length} transactions, ${data.bills.length} bills.`)) return;
      state = data; save(); render();
    } catch { alert('That file is not a valid backup.'); }
  });
  $('#reset-all').addEventListener('click', () => {
    if (confirm('Delete ALL transactions, bills and settings? This cannot be undone.')) {
      state = structuredClone(DEFAULT_STATE); save(); render();
    }
  });

  // ---------- global click delegation ----------
  document.addEventListener('click', (e) => {
    const el = e.target.closest('button, [data-close]');
    if (!el) return;
    const d = el.dataset;
    if (d.quick) openTx(d.quick);
    else if (d.close !== undefined) el.closest('dialog').close();
    else if (d.editTx) openTx(null, state.transactions.find((t) => t.id === d.editTx));
    else if (d.delTx) {
      if (!confirm('Delete this transaction?')) return;
      state.transactions = state.transactions.filter((t) => t.id !== d.delTx);
      state.billPayments = state.billPayments.filter((p) => p.txId !== d.delTx);
      save(); render();
    } else if (d.pay) payBill(d.pay);
    else if (d.editBill) openBill(state.bills.find((b) => b.id === d.editBill));
    else if (d.delBill) {
      if (!confirm('Delete this bill? Past payments stay in your transactions.')) return;
      state.bills = state.bills.filter((b) => b.id !== d.delBill);
      save(); render();
    } else if (d.delCat) {
      const [type, i] = d.delCat.split(':');
      state.categories[type].splice(Number(i), 1);
      save(); renderSettings();
    }
  });

  // ---------- render ----------
  function render() {
    const active = $('.view.active').id.replace('view-', '');
    if (active === 'dashboard') renderDashboard();
    else if (active === 'transactions') renderTransactions();
    else if (active === 'bills') renderBills();
    else renderSettings();
  }
  let resizeTimer;
  window.addEventListener('resize', () => { clearTimeout(resizeTimer); resizeTimer = setTimeout(() => { if ($('#view-dashboard.active')) renderTrend(dashMonth.value); }, 150); });
  render();
})();
