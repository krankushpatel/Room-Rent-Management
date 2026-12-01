import { esc, fmtMoney, fmtDate, buildUpiUri, todayIsoDate } from '../utils/format.js';
import { bi } from '../utils/i18n.js';

function wrapModal(title, bodyHtml, footerHtml = '') {
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-dialog">
        <div class="modal-header">
          <h3>${esc(title)}</h3>
          <button class="modal-close" data-action="close-modal">✕</button>
        </div>
        <div class="modal-body">${bodyHtml}</div>
        ${footerHtml ? `<div class="modal-footer">${footerHtml}</div>` : ''}
      </div>
    </div>
  `;
}

export function renderRenterModal(store) {
  const modal = store.modal;
  if (!modal) return '';
  const lang = store.language;
  const { linkInfo, ownerProfile, linkedRenter, bills, agreement } = store.renter;

  if (modal.type === 'join-property-confirm') {
    const preview = modal.payload;
    return wrapModal(
      `Join ${preview.ownerName || 'Property'}`,
      `
        <div class="info-banner emerald">
          <span class="material-symbols-rounded">verified</span>
          <div>Property Code <strong>${esc(preview.propertyCode)}</strong> found! Owner: <strong>${esc(preview.ownerName || 'Landlord')}</strong></div>
        </div>
        <form id="form-submit-join" class="form-grid">
          <div class="field"><label>Your Full Name *</label><input name="renterName" required value="${esc(store.profile?.renterName || store.user?.displayName || '')}" /></div>
          <div class="field"><label>Mobile Number *</label><input name="renterPhone" required value="${esc(store.profile?.renterPhone || '')}" /></div>
          <div class="field"><label>Preferred / Assigned Room</label><input name="requestedRoom" placeholder="e.g. 101" /></div>
          <div class="field"><label>Category</label>
            <select name="tenantCategory">
              <option value="BACHELOR">Bachelor</option>
              <option value="FAMILY">Family</option>
              <option value="STUDENT">Student</option>
              <option value="WORKING">Working</option>
            </select>
          </div>
          <div class="field"><label>Aadhaar Number (Optional)</label><input name="familyAadharNumber" /></div>
          <div class="field"><label>City / District</label><input name="district" /></div>
        </form>
      `,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-submit-join" type="submit">Send Join Request</button>`
    );
  }

  if (modal.type === 'renter-pay') {
    const openBills = bills.filter((b) => b.status !== 'PAID');
    const preBill = openBills.find((b) => Number(b.id) === Number(modal.payload?.billId)) || openBills[0] || null;
    const suggested = preBill
      ? Math.max(0, Number(preBill.totalBillAmount) - Number(preBill.paidAmount))
      : Math.max(0, Number(linkedRenter?.currentDueBalance || linkedRenter?.monthlyRent || 0));
    const upiId = ownerProfile?.upiId || '';
    const upiLink = upiId ? buildUpiUri({ upiId, name: ownerProfile?.ownerName || 'Landlord', amount: suggested, note: `Rent Room ${linkedRenter?.roomNumber || ''}` }) : '';

    return wrapModal(
      bi('Pay Rent & Record Receipt', 'किराया भुगतान दर्ज करें', lang),
      `
        ${upiId ? `
          <div class="info-banner emerald" style="justify-content:space-between;align-items:center;">
            <div><strong>Owner UPI ID:</strong> <code>${esc(upiId)}</code></div>
            <a class="btn btn-primary btn-sm" href="${esc(upiLink)}">Open UPI App</a>
          </div>
        ` : ''}
        <form id="form-renter-pay" class="form-grid">
          <div class="field full"><label>For Bill</label>
            <select name="billId">
              <option value="">General Rent Payment</option>
              ${openBills.map((b) => `<option value="${b.id}" ${preBill && Number(preBill.id) === Number(b.id) ? 'selected' : ''}>${esc(b.billMonthYear)} — Due ${esc(fmtMoney(Number(b.totalBillAmount) - Number(b.paidAmount)))}</option>`).join('')}
            </select>
          </div>
          <div class="field"><label>Amount Paid (₹) *</label><input name="amountPaid" type="number" required min="1" max="500000" step="0.01" value="${suggested}" /></div>
          <div class="field"><label>Payment Mode</label>
            <select name="paymentMode">
              <option value="UPI">UPI</option>
              <option value="BANK_TRANSFER">Bank Transfer</option>
              <option value="CASH">Cash</option>
            </select>
          </div>
          <div class="field full"><label>UTR / Transaction Reference</label><input name="transactionRef" placeholder="Enter UPI ref number" /></div>
          <div class="field full"><label>Remarks</label><input name="remarks" placeholder="Optional note" /></div>
        </form>
      `,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-renter-pay" type="submit">Confirm & Record Payment</button>`
    );
  }

  if (modal.type === 'renter-kyc') {
    const r = linkedRenter || {};
    return wrapModal(
      bi('My KYC Profile', 'मेरी KYC प्रोफ़ाइल', lang),
      `<form id="form-renter-kyc" class="form-grid">
        <div class="field"><label>Full Name *</label><input name="fullName" required value="${esc(r.fullName || '')}" /></div>
        <div class="field"><label>Mobile Number *</label><input name="mobileNumber" required value="${esc(r.mobileNumber || '')}" /></div>
        <div class="field"><label>Emergency Contact</label><input name="emergencyContact" value="${esc(r.emergencyContact || '')}" /></div>
        <div class="field"><label>Aadhaar Number</label><input name="familyAadharNumber" value="${esc(r.familyAadharNumber || '')}" /></div>
        <div class="field"><label>Category</label>
          <select name="tenantCategory">
            ${['BACHELOR', 'FAMILY', 'STUDENT', 'WORKING'].map((c) => `<option value="${c}" ${r.tenantCategory === c ? 'selected' : ''}>${c}</option>`).join('')}
          </select>
        </div>
        <div class="field"><label>Total Members</label><input name="totalFamilyMembers" type="number" min="1" value="${Number(r.totalFamilyMembers || 1)}" /></div>
        <div class="field full"><label>Village / Street Address</label><input name="villageStreet" value="${esc(r.villageStreet || '')}" /></div>
        <div class="field"><label>District</label><input name="district" value="${esc(r.district || '')}" /></div>
        <div class="field"><label>State</label><input name="stateName" value="${esc(r.stateName || '')}" /></div>
        <div class="field"><label>Pincode</label><input name="pincode" value="${esc(r.pincode || '')}" /></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-renter-kyc" type="submit">Save KYC</button>`
    );
  }

  if (modal.type === 'renter-agreement') {
    return wrapModal(
      bi('Rent Agreement', 'रेंट एग्रीमेंट', lang),
      !agreement
        ? `<p style="color:var(--text-secondary);">Your landlord has not uploaded a rent agreement PDF yet.</p>`
        : `
          <div class="card">
            <div class="entity-title">${esc(agreement.fileName)}</div>
            <div class="entity-sub" style="margin-top:4px;">
              Period: ${esc(agreement.startDate || '—')} to ${esc(agreement.endDate || '—')} • Notice: ${esc(agreement.noticePeriod || '30 days')}
            </div>
            ${agreement.notes ? `<p style="font-size:13px;margin-top:8px;">${esc(agreement.notes)}</p>` : ''}
            <div style="margin-top:14px;display:flex;gap:8px;flex-wrap:wrap;">
              ${agreement.pdfBase64 ? `<button class="btn btn-blue btn-sm" data-action="open-renter-agreement-pdf">Open PDF</button>` : ''}
              ${agreement.renterAcknowledged
                ? `<span class="pill pill-paid">Acknowledged on ${esc(fmtDate(agreement.acknowledgedAt))}</span>`
                : `<button class="btn btn-primary btn-sm" data-action="acknowledge-agreement">Acknowledge Agreement</button>`}
            </div>
          </div>
        `,
      `<button class="btn btn-secondary" data-action="close-modal">Close</button>`
    );
  }

  if (modal.type === 'renter-raise-issue') {
    return wrapModal(
      bi('Raise Maintenance Issue', 'शिकायत दर्ज करें', lang),
      `<form id="form-renter-issue" class="form-grid">
        <div class="field"><label>Category</label>
          <select name="category">
            <option value="WATER">Water</option>
            <option value="ELECTRICITY">Electricity</option>
            <option value="PLUMBING">Plumbing</option>
            <option value="WIFI">WiFi</option>
            <option value="CLEANING">Cleaning</option>
            <option value="REPAIRS">Repairs</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
        <div class="field"><label>Urgency</label>
          <select name="urgency">
            <option value="NORMAL">Normal</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>
        <div class="field full"><label>Issue Title *</label><input name="title" required placeholder="e.g. Bathroom tap leaking" /></div>
        <div class="field full"><label>Description</label><textarea name="description" placeholder="Describe the problem..."></textarea></div>
        <div class="field full"><label>Attach Photo (Optional)</label><input name="issuePhoto" type="file" accept="image/*" /></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-renter-issue" type="submit">Submit Issue</button>`
    );
  }

  if (modal.type === 'renter-vacate') {
    return wrapModal(
      bi('Submit Room Vacate Notice', 'कमरा खाली करने का नोटिस भेजें', lang),
      `<form id="form-renter-vacate" class="form-grid">
        <div class="field full"><label>Planned Move-out Date *</label><input name="requestedMoveOutDate" type="date" required value="${esc(todayIsoDate())}" /></div>
        <div class="field full"><label>Reason (Optional)</label><textarea name="reason" placeholder="Relocating for work / study..."></textarea></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-danger" form="form-renter-vacate" type="submit">Send Vacate Notice</button>`
    );
  }

  return '';
}
