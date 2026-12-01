import { esc, fmtMoney, fmtDate } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { statusPill, emptyState } from '../components/ui.js';

export function renderRenterBills(store) {
  const lang = store.language;
  const { linkInfo, bills, payments } = store.renter;
  if (!linkInfo || linkInfo.status !== 'ACTIVE') {
    return emptyState({ icon: 'receipt_long', title: bi('Link a property first', 'पहले प्रॉपर्टी से जुड़ें', lang) });
  }

  return `
    <div class="section-head">
      <h2>${esc(bi('My Bills & Payment Receipts', 'मेरे बिल और भुगतान रसीदें', lang))}</h2>
      <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="renter-pay">
        <span class="material-symbols-rounded">payments</span> ${esc(bi('Record Payment', 'भुगतान दर्ज करें', lang))}
      </button>
    </div>

    <h3 style="margin-bottom:10px;">${esc(bi('Monthly Bills', 'मासिक बिल', lang))} (${bills.length})</h3>
    ${bills.length === 0
      ? emptyState({ icon: 'receipt_long', title: bi('No bills generated yet', 'अभी कोई बिल नहीं बना है', lang) })
      : `<div class="list-grid" style="margin-bottom:22px;">${bills.map((b) => {
        const remaining = Math.max(0, Number(b.totalBillAmount || 0) - Number(b.paidAmount || 0));
        const pillVar = b.status === 'PAID' ? 'paid' : b.status === 'PARTIAL' ? 'amber' : 'due';
        return `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(b.billMonthYear)}</div>
                <div class="entity-sub">Room ${esc(b.roomNumber)} • ${esc(fmtDate(b.createdDate))}</div>
              </div>
              ${statusPill(b.status, pillVar)}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>Rent</label><strong>${esc(fmtMoney(b.rentAmount))}</strong></div>
              <div class="metric-cell"><label>Electricity</label><strong>${esc(fmtMoney(b.electricityCost))} (${Number(b.electricityUnits || 0)}u)</strong></div>
              <div class="metric-cell"><label>Total / Paid</label><strong>${esc(fmtMoney(b.totalBillAmount))} / ${esc(fmtMoney(b.paidAmount))}</strong></div>
            </div>
            ${b.status !== 'PAID' ? `
              <div class="entity-actions">
                <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="renter-pay" data-bill-id="${b.id}">
                  <span class="material-symbols-rounded">payments</span> Pay ${esc(fmtMoney(remaining))}
                </button>
              </div>
            ` : ''}
          </div>
        `;
      }).join('')}</div>`}

    <h3 style="margin-bottom:10px;">${esc(bi('Payment Receipts', 'भुगतान रसीदें', lang))} (${payments.length})</h3>
    ${payments.length === 0
      ? emptyState({ icon: 'payments', title: bi('No payment receipts yet', 'अभी कोई रसीद नहीं है', lang) })
      : `<div class="table-wrap">
          <table>
            <thead><tr><th>Date</th><th>Month</th><th>Mode</th><th>Amount</th><th>Receipt</th></tr></thead>
            <tbody>
              ${payments.map((p) => `
                <tr>
                  <td>${esc(p.paymentDateFormatted || fmtDate(p.paymentDate))}</td>
                  <td>${esc(p.billMonthYear || 'Rent Payment')}</td>
                  <td>${statusPill(p.paymentMode || 'UPI', 'paid')}</td>
                  <td><strong style="color:var(--paid-text);">${esc(fmtMoney(p.amountPaid))}</strong></td>
                  <td><button class="btn btn-secondary btn-sm" data-action="print-renter-payment" data-id="${p.id}">Print</button></td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>`}
  `;
}
