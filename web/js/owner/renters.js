import { esc, fmtMoney, buildWhatsAppUrl } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { statusPill, emptyState } from '../components/ui.js';

export function renderOwnerRenters(store) {
  const lang = store.language;
  const { renters, rooms, agreements } = store.owner;
  const filter = store.ownerRentersFilter;
  const q = String(store.ownerRentersSearch || '').trim().toLowerCase();

  const filters = [
    { id: 'ALL', label: bi(`All (${renters.length})`, `सभी (${renters.length})`, lang) },
    { id: 'DUE', label: bi(`Due (${renters.filter((r) => Number(r.currentDueBalance || 0) > 0).length})`, `बकाया (${renters.filter((r) => Number(r.currentDueBalance || 0) > 0).length})`, lang) },
    { id: 'PAID', label: bi(`Paid (${renters.filter((r) => Number(r.currentDueBalance || 0) <= 0).length})`, `चुकाया (${renters.filter((r) => Number(r.currentDueBalance || 0) <= 0).length})`, lang) },
    { id: 'ROOMS', label: bi(`All Rooms (${rooms.length})`, `सभी कमरे (${rooms.length})`, lang) },
    { id: 'VACANT', label: bi(`Vacant (${rooms.filter((r) => !r.isOccupied).length})`, `खाली (${rooms.filter((r) => !r.isOccupied).length})`, lang) }
  ];

  const showingRooms = filter === 'ROOMS' || filter === 'VACANT';
  let contentHtml = '';

  if (showingRooms) {
    const filteredRooms = rooms
      .filter((r) => (filter === 'VACANT' ? !r.isOccupied : true))
      .filter((r) => !q || String(r.roomNumber || '').toLowerCase().includes(q) || String(r.floor || '').toLowerCase().includes(q));

    if (filteredRooms.length === 0) {
      contentHtml = emptyState({
        icon: 'meeting_room',
        title: bi('No rooms found', 'कोई कमरा नहीं मिला', lang),
        subtitle: bi('Add rooms to assign tenants and track occupancy.', 'किरायेदार जोड़ने के लिए कमरे जोड़ें।', lang),
        actionHtml: `<button class="btn btn-primary" data-action="open-modal" data-modal="add-room"><span class="material-symbols-rounded">add</span> ${esc(bi('Add Room', 'कमरा जोड़ें', lang))}</button>`
      });
    } else {
      contentHtml = `<div class="list-grid">${filteredRooms.map((room) => {
        const tenant = renters.find((rn) => String(rn.roomNumber) === String(room.roomNumber));
        return `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">Room ${esc(room.roomNumber)}</div>
                <div class="entity-sub">${esc(room.floor || 'Ground Floor')}${tenant ? ` • ${esc(tenant.fullName)}` : ''}</div>
              </div>
              ${room.isOccupied ? statusPill(bi('OCCUPIED', 'भरा हुआ', lang), 'paid') : statusPill(bi('VACANT', 'खाली', lang), 'amber')}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>${esc(bi('Rent', 'किराया', lang))}</label><strong>${esc(fmtMoney(room.defaultMonthlyRent))}</strong></div>
              <div class="metric-cell"><label>${esc(bi('Water', 'पानी', lang))}</label><strong>${esc(fmtMoney(room.defaultWaterBill))}</strong></div>
              <div class="metric-cell"><label>${esc(bi('Unit Rate', 'यूनिट दर', lang))}</label><strong>₹${Number(room.electricityUnitRate || 0)}/u</strong></div>
            </div>
            <div class="entity-actions">
              ${!room.isOccupied ? `<button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="add-renter" data-room="${esc(room.roomNumber)}"><span class="material-symbols-rounded">person_add</span> ${esc(bi('Add Tenant', 'किरायेदार जोड़ें', lang))}</button>` : ''}
              <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="edit-room" data-id="${room.id}"><span class="material-symbols-rounded">edit</span> ${esc(bi('Edit', 'बदलें', lang))}</button>
              <button class="btn btn-danger btn-sm" data-action="delete-room" data-id="${room.id}"><span class="material-symbols-rounded">delete</span></button>
            </div>
          </div>
        `;
      }).join('')}</div>`;
    }
  } else {
    const filteredRenters = renters
      .filter((r) => {
        const due = Number(r.currentDueBalance || 0);
        if (filter === 'DUE') return due > 0;
        if (filter === 'PAID') return due <= 0;
        return true;
      })
      .filter((r) => {
        if (!q) return true;
        return [r.fullName, r.roomNumber, r.mobileNumber].some((v) => String(v || '').toLowerCase().includes(q));
      });

    if (filteredRenters.length === 0) {
      contentHtml = emptyState({
        icon: 'groups',
        title: bi('No renters found', 'कोई किरायेदार नहीं मिला', lang),
        subtitle: bi('Add your first tenant or adjust the search/filter.', 'अपना पहला किरायेदार जोड़ें या फ़िल्टर बदलें।', lang),
        actionHtml: `<button class="btn btn-primary" data-action="open-modal" data-modal="add-renter"><span class="material-symbols-rounded">person_add</span> ${esc(bi('Add Renter', 'किरायेदार जोड़ें', lang))}</button>`
      });
    } else {
      contentHtml = `<div class="list-grid">${filteredRenters.map((r) => {
        const due = Number(r.currentDueBalance || 0);
        const hasAgreement = Boolean(agreements[Number(r.id)]);
        const waMsg = `Namaste ${r.fullName}, Room ${r.roomNumber} ka current rent due ${fmtMoney(due)} hai. Kripya samay par pay kar dein.`;
        return `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(r.fullName)}</div>
                <div class="entity-sub">
                  Room ${esc(r.roomNumber)} • ${esc(r.mobileNumber || 'No phone')}
                  ${r.linkStatus === 'ACTIVE' ? ' • <strong style="color:var(--brand-primary);">App Linked</strong>' : ''}
                </div>
              </div>
              ${due > 0
                ? statusPill(`${bi('DUE', 'बकाया', lang)} ${fmtMoney(due)}`, 'due')
                : due < 0
                  ? statusPill(`${bi('ADV', 'एडवांस', lang)} ${fmtMoney(Math.abs(due))}`, 'blue')
                  : statusPill(bi('PAID', 'चुकाया', lang), 'paid')}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>${esc(bi('Monthly Rent', 'मासिक किराया', lang))}</label><strong>${esc(fmtMoney(r.monthlyRent))}</strong></div>
              <div class="metric-cell"><label>${esc(bi('Security', 'सिक्योरिटी', lang))}</label><strong>${esc(fmtMoney(r.securityPaid))}</strong></div>
              <div class="metric-cell"><label>${esc(bi('Meter', 'मीटर', lang))}</label><strong>${Number(r.initialElectricityMeter || 0)} u</strong></div>
            </div>
            <div class="entity-actions">
              <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="collect-payment" data-id="${r.id}">
                <span class="material-symbols-rounded">payments</span> ${esc(bi('Collect', 'वसूली', lang))}
              </button>
              <button class="btn btn-blue btn-sm" data-action="open-modal" data-modal="generate-bill" data-id="${r.id}">
                <span class="material-symbols-rounded">receipt_long</span> ${esc(bi('Bill', 'बिल', lang))}
              </button>
              <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="renter-ledger" data-id="${r.id}">
                <span class="material-symbols-rounded">history</span> ${esc(bi('Ledger', 'खाता', lang))}${hasAgreement ? ' • PDF' : ''}
              </button>
              <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="edit-renter" data-id="${r.id}" title="Edit">
                <span class="material-symbols-rounded">edit</span>
              </button>
              ${r.mobileNumber && due > 0 ? `
                <a class="btn btn-amber btn-sm" href="${esc(buildWhatsAppUrl(r.mobileNumber, waMsg))}" target="_blank" rel="noopener" title="WhatsApp Reminder">
                  <span class="material-symbols-rounded">chat</span>
                </a>
              ` : ''}
            </div>
          </div>
        `;
      }).join('')}</div>`;
    }
  }

  return `
    <div class="section-head">
      <h2>${esc(bi('Renters & Rooms', 'किरायेदार और कमरे', lang))}</h2>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="add-room">
          <span class="material-symbols-rounded">add_home</span> ${esc(bi('Add Room', 'कमरा जोड़ें', lang))}
        </button>
        <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="add-renter">
          <span class="material-symbols-rounded">person_add</span> ${esc(bi('Add Renter', 'किरायेदार जोड़ें', lang))}
        </button>
      </div>
    </div>

    <!-- Slim Search Box above Filter Chips (Matches Android Renters Tab) -->
    <div class="search-bar">
      <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">search</span>
      <input
        type="text"
        id="owner-renters-search"
        value="${esc(store.ownerRentersSearch)}"
        placeholder="${esc(bi('Search tenant name, room number or phone...', 'किरायेदार का नाम, कमरा या फ़ोन खोजें...', lang))}"
      />
      ${store.ownerRentersSearch ? `<button class="btn btn-sm" style="padding:2px 6px;min-height:24px;" data-action="clear-renters-search">✕</button>` : ''}
    </div>

    <div class="chip-row">
      ${filters.map((f) => `
        <button class="chip ${filter === f.id ? 'active' : ''}" data-action="set-renters-filter" data-filter="${f.id}">
          ${esc(f.label)}
        </button>
      `).join('')}
    </div>

    ${contentHtml}
  `;
}
