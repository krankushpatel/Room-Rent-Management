import { esc, fmtMoney, fmtDate } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { unseenDot, statusPill, emptyState } from '../components/ui.js';

export function renderOwnerReports(store, unseen) {
  const lang = store.language;
  const sub = store.ownerReportsSubTab;
  const { payments, expenses, bills } = store.owner;

  const tabs = [
    { idx: 0, label: bi('Net Profit (P&L)', 'शुद्ध लाभ (P&L)', lang), dot: unseen.hasUnseenPnl },
    { idx: 1, label: bi('Electricity Audit', 'बिजली ऑडिट', lang), dot: unseen.hasUnseenElectricity },
    { idx: 2, label: bi('Payment Logs', 'भुगतान लॉग', lang), dot: unseen.hasUnseenPayments },
    { idx: 3, label: bi('Expenses', 'खर्च', lang), dot: unseen.hasUnseenExpenses }
  ];

  const totalCollected = payments.reduce((s, p) => s + Number(p.amountPaid || 0), 0);
  const totalExpenses = expenses.reduce((s, e) => s + Number(e.amount || 0), 0);
  const netProfit = totalCollected - totalExpenses;
  const totalBilled = bills.reduce((s, b) => s + Number(b.totalBillAmount || 0), 0);

  let body = '';
  if (sub === 0) {
    body = `
      <div class="stat-grid-2x2">
        <div class="card">
          <div style="font-size:12px;color:var(--text-muted);font-weight:700;">${esc(bi('Total Rent Collected', 'कुल किराया वसूली', lang))}</div>
          <div style="font-size:26px;font-weight:800;color:var(--paid-text);margin-top:6px;">${esc(fmtMoney(totalCollected))}</div>
        </div>
        <div class="card">
          <div style="font-size:12px;color:var(--text-muted);font-weight:700;">${esc(bi('Total Property Expenses', 'कुल प्रॉपर्टी खर्च', lang))}</div>
          <div style="font-size:26px;font-weight:800;color:var(--due-text);margin-top:6px;">${esc(fmtMoney(totalExpenses))}</div>
        </div>
        <div class="card">
          <div style="font-size:12px;color:var(--text-muted);font-weight:700;">${esc(bi('Net Profit (P&L)', 'शुद्ध मुनाफ़ा', lang))}</div>
          <div style="font-size:26px;font-weight:800;color:${netProfit >= 0 ? 'var(--brand-primary)' : 'var(--due-text)'};margin-top:6px;">${esc(fmtMoney(netProfit))}</div>
        </div>
        <div class="card">
          <div style="font-size:12px;color:var(--text-muted);font-weight:700;">${esc(bi('Total Billed', 'कुल बिल राशि', lang))}</div>
          <div style="font-size:26px;font-weight:800;margin-top:6px;">${esc(fmtMoney(totalBilled))}</div>
        </div>
      </div>
    `;
  } else if (sub === 1) {
    const elecBills = bills.filter((b) => Number(b.electricityUnits || 0) > 0 || Number(b.electricityCost || 0) > 0);
    const totalUnits = elecBills.reduce((s, b) => s + Number(b.electricityUnits || 0), 0);
    const totalElecRev = elecBills.reduce((s, b) => s + Number(b.electricityCost || 0), 0);

    body = `
      <div class="info-banner amber" style="margin-bottom:14px;">
        <span class="material-symbols-rounded">bolt</span>
        <div><strong>${totalUnits} units</strong> billed across ${elecBills.length} bills • Total Electricity Billed: <strong>${esc(fmtMoney(totalElecRev))}</strong></div>
      </div>
      ${elecBills.length === 0 ? emptyState({ icon: 'bolt', title: bi('No electricity audit entries yet', 'कोई बिजली रिकॉर्ड नहीं', lang) }) : `
        <div class="table-wrap">
          <table>
            <thead><tr><th>Tenant</th><th>Room</th><th>Month</th><th>Meter</th><th>Units</th><th>Amount</th></tr></thead>
            <tbody>
              ${elecBills.map((b) => `
                <tr>
                  <td><strong>${esc(b.renterName)}</strong></td>
                  <td>${esc(b.roomNumber)}</td>
                  <td>${esc(b.billMonthYear)}</td>
                  <td>${Number(b.previousElectricityMeter || 0)} → ${Number(b.currentElectricityMeter || 0)}</td>
                  <td>${Number(b.electricityUnits || 0)} u</td>
                  <td><strong>${esc(fmtMoney(b.electricityCost))}</strong></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    `;
  } else if (sub === 2) {
    body = payments.length === 0
      ? emptyState({ icon: 'payments', title: bi('No payments recorded yet', 'अभी कोई भुगतान दर्ज नहीं है', lang) })
      : `
        <div class="table-wrap">
          <table>
            <thead><tr><th>Date</th><th>Tenant</th><th>Room</th><th>Mode</th><th>Amount</th><th>Receipt</th></tr></thead>
            <tbody>
              ${payments.map((p) => `
                <tr>
                  <td>${esc(p.paymentDateFormatted || fmtDate(p.paymentDate))}</td>
                  <td><strong>${esc(p.renterName)}</strong></td>
                  <td>${esc(p.roomNumber)}</td>
                  <td>${statusPill(p.paymentMode || 'CASH', p.paidBy === 'RENTER_APP' ? 'blue' : 'paid')}</td>
                  <td><strong style="color:var(--paid-text);">${esc(fmtMoney(p.amountPaid))}</strong></td>
                  <td><button class="btn btn-secondary btn-sm" data-action="print-payment" data-id="${p.id}">Print</button></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `;
  } else {
    body = `
      <div style="margin-bottom:12px;display:flex;justify-content:flex-end;">
        <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="add-expense">
          <span class="material-symbols-rounded">add</span> ${esc(bi('Add Expense', 'खर्च जोड़ें', lang))}
        </button>
      </div>
      ${expenses.length === 0 ? emptyState({ icon: 'receipt', title: bi('No expenses recorded', 'कोई खर्च दर्ज नहीं है', lang) }) : `
        <div class="list-stack">
          ${expenses.map((e) => `
            <div class="entity-card">
              <div class="entity-head">
                <div>
                  <div class="entity-title">${esc(e.category)}</div>
                  <div class="entity-sub">${esc(e.dateFormatted || fmtDate(e.dateMs))}${e.notes ? ` • ${esc(e.notes)}` : ''}</div>
                </div>
                <div style="display:flex;align-items:center;gap:10px;">
                  <strong style="color:var(--due-text);font-size:16px;">${esc(fmtMoney(e.amount))}</strong>
                  <button class="btn btn-danger btn-sm" data-action="delete-expense" data-id="${e.id}"><span class="material-symbols-rounded">delete</span></button>
                </div>
              </div>
            </div>
          `).join('')}
        </div>
      `}
    `;
  }

  return `
    <div class="section-head">
      <h2>${esc(bi('Financial Reports & Ledger', 'वित्तीय रिपोर्ट्स और खाता', lang))}</h2>
      <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="renters-data">
        <span class="material-symbols-rounded">download</span> ${esc(bi('Export CSV', 'CSV एक्सपोर्ट', lang))}
      </button>
    </div>
    <div class="subtab-row">
      ${tabs.map((tb) => `
        <button class="chip ${sub === tb.idx ? 'active' : ''}" data-action="set-reports-subtab" data-subtab="${tb.idx}">
          ${esc(tb.label)}
          ${unseenDot(tb.dot, true)}
        </button>
      `).join('')}
    </div>
    ${body}
  `;
}
