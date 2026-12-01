import { esc, fmtMoney, fmtDate, buildWhatsAppUrl } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { statusPill, emptyState } from '../components/ui.js';

export function renderOwnerBills(store) {
  const lang = store.language;
  const { bills, renters } = store.owner;
  const filter = store.ownerBillsFilter;
  const q = String(store.ownerBillsSearch || '').trim().toLowerCase();

  const filtered = bills
    .filter((b) => (filter === 'ALL' ? true : b.status === filter))
    .filter((b) => !q || [b.renterName, b.roomNumber, b.billMonthYear].some((v) => String(v || '').toLowerCase().includes(q)));

  const filters = ['ALL', 'UNPAID', 'PARTIAL', 'PAID'];

  return `
    <div class="section-head">
      <h2>${esc(bi('Rent & Utility Bills', 'किराया और बिजली बिल', lang))}</h2>
      <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="generate-bill">
        <span class="material-symbols-rounded">add_circle</span> ${esc(bi('Generate Bill', 'नया बिल बनाएं', lang))}
      </button>
    </div>

    <div class="search-bar">
      <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">search</span>
      <input
        type="text"
        id="owner-bills-search"
        value="${esc(store.ownerBillsSearch)}"
        placeholder="${esc(bi('Search bills by tenant, room or month...', 'किरायेदार, कमरा या महीने से बिल खोजें...', lang))}"
      />
    </div>

    <div class="chip-row">
      ${filters.map((f) => `
        <button class="chip ${filter === f ? 'active' : ''}" data-action="set-bills-filter" data-filter="${f}">
          ${esc(f)} (${f === 'ALL' ? bills.length : bills.filter((b) => b.status === f).length})
        </button>
      `).join('')}
    </div>

    ${filtered.length === 0 ? emptyState({
      icon: 'receipt_long',
      title: bi('No bills yet', 'अभी कोई बिल नहीं है', lang),
      subtitle: bi('Generate monthly rent & electricity bills for your tenants.', 'अपने किरायेदारों के लिए मासिक किराया और बिजली बिल बनाएं।', lang),
      actionHtml: `<button class="btn btn-primary" data-action="open-modal" data-modal="generate-bill">${esc(bi('Generate Bill', 'बिल बनाएं', lang))}</button>`
    }) : `<div class="list-grid">${filtered.map((b) => {
      const remaining = Math.max(0, Number(b.totalBillAmount || 0) - Number(b.paidAmount || 0));
      const renter = renters.find((r) => Number(r.id) === Number(b.renterId));
      const pillVar = b.status === 'PAID' ? 'paid' : b.status === 'PARTIAL' ? 'amber' : 'due';
      const waText = `Bill for ${b.billMonthYear} (Room ${b.roomNumber}): Rent ${fmtMoney(b.rentAmount)}, Electricity ${fmtMoney(b.electricityCost)} (${b.electricityUnits || 0}u), Water ${fmtMoney(b.waterCharge)}. Total: ${fmtMoney(b.totalBillAmount)}, Remaining: ${fmtMoney(remaining)}.`;

      return `
        <div class="entity-card">
          <div class="entity-head">
            <div>
              <div class="entity-title">${esc(b.renterName)} • Room ${esc(b.roomNumber)}</div>
              <div class="entity-sub">${esc(b.billMonthYear)} • ${esc(fmtDate(b.createdDate))}</div>
            </div>
            ${statusPill(b.status, pillVar)}
          </div>
          <div class="entity-metrics">
            <div class="metric-cell"><label>${esc(bi('Rent', 'किराया', lang))}</label><strong>${esc(fmtMoney(b.rentAmount))}</strong></div>
            <div class="metric-cell"><label>${esc(bi('Electricity', 'बिजली', lang))}</label><strong>${esc(fmtMoney(b.electricityCost))} (${Number(b.electricityUnits || 0)}u)</strong></div>
            <div class="metric-cell"><label>${esc(bi('Total / Paid', 'कुल / मिला', lang))}</label><strong>${esc(fmtMoney(b.totalBillAmount))} / ${esc(fmtMoney(b.paidAmount))}</strong></div>
          </div>
          <div class="entity-actions">
            ${b.status !== 'PAID' && renter ? `
              <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="collect-payment" data-id="${renter.id}" data-bill-id="${b.id}">
                <span class="material-symbols-rounded">payments</span> ${esc(bi('Record Pay', 'पेमेंट दर्ज करें', lang))} (${esc(fmtMoney(remaining))})
              </button>
            ` : ''}
            ${renter?.mobileNumber ? `
              <a class="btn btn-amber btn-sm" href="${esc(buildWhatsAppUrl(renter.mobileNumber, waText))}" target="_blank" rel="noopener">
                <span class="material-symbols-rounded">share</span> WhatsApp
              </a>
            ` : ''}
            <button class="btn btn-danger btn-sm" data-action="delete-bill" data-id="${b.id}">
              <span class="material-symbols-rounded">delete</span>
            </button>
          </div>
        </div>
      `;
    }).join('')}</div>`}
  `;
}
