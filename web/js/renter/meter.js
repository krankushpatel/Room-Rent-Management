import { esc, fmtMoney, fmtDateTime, currentMonthYear } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { statusPill, emptyState } from '../components/ui.js';

export function renderRenterMeter(store) {
  const lang = store.language;
  const { linkInfo, linkedRenter, meterSubmissions } = store.renter;
  if (!linkInfo || linkInfo.status !== 'ACTIVE') {
    return emptyState({ icon: 'electric_meter', title: bi('Link a property first', 'पहले प्रॉपर्टी से जुड़ें', lang) });
  }

  const prevMeter = Number(linkedRenter?.initialElectricityMeter || 0);
  const rate = Number(linkedRenter?.electricityUnitRate || 10);

  return `
    <div class="section-head">
      <h2>${esc(bi('Electricity Meter Reading', 'बिजली मीटर रीडिंग', lang))}</h2>
    </div>

    <div class="card" style="margin-bottom:18px;">
      <h3 style="margin-bottom:12px;">${esc(bi('Submit New Meter Reading', 'नई मीटर रीडिंग भेजें', lang))}</h3>
      <form id="form-renter-meter" class="form-grid">
        <div class="field"><label>Billing Month *</label><input name="billMonthYear" required value="${esc(currentMonthYear())}" /></div>
        <div class="field"><label>Bill Type</label>
          <select name="billType">
            <option value="FULL_BILL">Full Monthly Bill (Rent + Elec + Water)</option>
            <option value="ELECTRICITY_ONLY">Electricity Only</option>
          </select>
        </div>
        <div class="field"><label>Previous Reading</label><input name="previousReading" type="number" step="0.1" value="${prevMeter}" /></div>
        <div class="field"><label>Current Meter Reading *</label><input name="currentReading" type="number" step="0.1" required min="${prevMeter}" placeholder="e.g. ${prevMeter + 40}" /></div>
        <div class="field full"><label>Meter Photo (Optional)</label><input name="meterPhoto" type="file" accept="image/*" /></div>
        <div class="field full"><label>Note for Owner</label><input name="note" placeholder="Optional note..." /></div>
        <div class="field full" style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;">
          <span style="font-size:12.5px;color:var(--text-muted);">Rate: ₹${rate}/unit • Water: ${esc(fmtMoney(linkedRenter?.fixedWaterCharge || 0))} • Rent: ${esc(fmtMoney(linkedRenter?.monthlyRent || 0))}</span>
          <button class="btn btn-primary" type="submit"><span class="material-symbols-rounded">send</span> ${esc(bi('Submit for Approval', 'अप्रूवल के लिए भेजें', lang))}</button>
        </div>
      </form>
    </div>

    <h3 style="margin-bottom:10px;">${esc(bi('Submission History', 'पिछली रीडिंग हिस्ट्री', lang))} (${meterSubmissions.length})</h3>
    ${meterSubmissions.length === 0
      ? emptyState({ icon: 'history', title: bi('No meter submissions yet', 'अभी कोई मीटर रीडिंग नहीं भेजी गई', lang) })
      : `<div class="list-stack">${meterSubmissions.map((m) => {
        const pillVar = m.status === 'APPROVED' ? 'paid' : m.status === 'REJECTED' ? 'due' : 'amber';
        return `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(m.billMonthYear)} • ${Number(m.previousReading || 0)} → ${Number(m.currentReading || 0)}</div>
                <div class="entity-sub">${esc(fmtDateTime(m.createdAt))}${m.reviewedAt ? ` • Reviewed ${esc(fmtDateTime(m.reviewedAt))}` : ''}</div>
              </div>
              ${statusPill(m.status, pillVar)}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>Electricity</label><strong>${esc(fmtMoney(m.calculatedElectricityCost))}</strong></div>
              <div class="metric-cell"><label>Est. Total</label><strong>${esc(fmtMoney(m.estimatedTotal))}</strong></div>
              <div class="metric-cell"><label>Type</label><strong>${esc(m.billType === 'ELECTRICITY_ONLY' ? 'Elec Only' : 'Full Bill')}</strong></div>
            </div>
            ${m.rejectionReason ? `<div class="info-banner red"><strong>Rejection Reason:</strong> ${esc(m.rejectionReason)}</div>` : ''}
          </div>
        `;
      }).join('')}</div>`}
  `;
}
