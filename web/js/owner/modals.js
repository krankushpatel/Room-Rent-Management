import { esc, fmtMoney, fmtDate, currentMonthYear, todayIsoDate } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { statusPill } from '../components/ui.js';

function wrapModal(title, bodyHtml, footerHtml = '', wide = false) {
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-dialog ${wide ? 'wide' : ''}">
        <div class="modal-header">
          <h3>${esc(title)}</h3>
          <button class="modal-close" data-action="close-modal" aria-label="Close">✕</button>
        </div>
        <div class="modal-body">${bodyHtml}</div>
        ${footerHtml ? `<div class="modal-footer">${footerHtml}</div>` : ''}
      </div>
    </div>
  `;
}

export function renderOwnerModal(store) {
  const modal = store.modal;
  if (!modal) return '';
  const lang = store.language;
  const { rooms, renters, bills, payments, pastRenters, agreements, issues, joinRequests } = store.owner;

  if (modal.type === 'add-room' || modal.type === 'edit-room') {
    const existing = modal.type === 'edit-room' ? rooms.find((r) => Number(r.id) === Number(modal.payload?.id)) : null;
    return wrapModal(
      existing ? bi('Edit Room', 'कमरा संपादित करें', lang) : bi('Add New Room', 'नया कमरा जोड़ें', lang),
      `<form id="form-room" class="form-grid" data-edit-id="${existing?.id || ''}">
        <div class="field"><label>Room Number *</label><input name="roomNumber" required value="${esc(existing?.roomNumber || '')}" placeholder="e.g. 101" /></div>
        <div class="field"><label>Floor</label><input name="floor" value="${esc(existing?.floor || 'Ground Floor')}" /></div>
        <div class="field"><label>Default Monthly Rent (₹)</label><input name="defaultMonthlyRent" type="number" min="0" value="${Number(existing?.defaultMonthlyRent || 5000)}" /></div>
        <div class="field"><label>Default Water Bill (₹)</label><input name="defaultWaterBill" type="number" min="0" value="${Number(existing?.defaultWaterBill || 0)}" /></div>
        <div class="field"><label>Electricity Rate (₹/unit)</label><input name="electricityUnitRate" type="number" step="0.5" min="0" value="${Number(existing?.electricityUnitRate || 10)}" /></div>
        <div class="field"><label>Occupancy</label>
          <select name="isOccupied">
            <option value="false" ${!existing?.isOccupied ? 'selected' : ''}>Vacant</option>
            <option value="true" ${existing?.isOccupied ? 'selected' : ''}>Occupied</option>
          </select>
        </div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-room" type="submit">${existing ? 'Save Room' : 'Add Room'}</button>`
    );
  }

  if (modal.type === 'add-renter' || modal.type === 'edit-renter') {
    const existing = modal.type === 'edit-renter' ? renters.find((r) => Number(r.id) === Number(modal.payload?.id)) : null;
    const preRoom = modal.payload?.room || existing?.roomNumber || '';
    const matchedRoom = rooms.find((r) => String(r.roomNumber) === String(preRoom));
    return wrapModal(
      existing ? bi('Edit Renter', 'किरायेदार संपादित करें', lang) : bi('Add New Renter', 'नया किरायेदार जोड़ें', lang),
      `<form id="form-renter" class="form-grid" data-edit-id="${existing?.id || ''}">
        <div class="field"><label>Full Name *</label><input name="fullName" required value="${esc(existing?.fullName || '')}" /></div>
        <div class="field"><label>Mobile Number *</label><input name="mobileNumber" required value="${esc(existing?.mobileNumber || '')}" /></div>
        <div class="field"><label>Room Number *</label>
          <input name="roomNumber" required list="rooms-datalist" value="${esc(preRoom)}" placeholder="101" />
          <datalist id="rooms-datalist">${rooms.map((rm) => `<option value="${esc(rm.roomNumber)}"></option>`).join('')}</datalist>
        </div>
        <div class="field"><label>Monthly Rent (₹) *</label><input name="monthlyRent" type="number" required min="0" value="${Number(existing?.monthlyRent ?? matchedRoom?.defaultMonthlyRent ?? 5000)}" /></div>
        <div class="field"><label>Move-in Date</label><input name="moveInDate" type="date" value="${esc(existing?.moveInDate || todayIsoDate())}" /></div>
        <div class="field"><label>Initial Meter Reading</label><input name="initialElectricityMeter" type="number" step="0.1" value="${Number(existing?.initialElectricityMeter || 0)}" /></div>
        <div class="field"><label>Electricity Unit Rate (₹)</label><input name="electricityUnitRate" type="number" step="0.5" value="${Number(existing?.electricityUnitRate ?? matchedRoom?.electricityUnitRate ?? 10)}" /></div>
        <div class="field"><label>Fixed Water Charge (₹)</label><input name="fixedWaterCharge" type="number" value="${Number(existing?.fixedWaterCharge ?? matchedRoom?.defaultWaterBill ?? 0)}" /></div>
        <div class="field"><label>Security Paid (₹)</label><input name="securityPaid" type="number" value="${Number(existing?.securityPaid || 0)}" /></div>
        <div class="field"><label>Current Due Balance (₹)</label><input name="currentDueBalance" type="number" value="${Number(existing?.currentDueBalance || 0)}" /></div>
        <div class="field"><label>Aadhaar Number</label><input name="familyAadharNumber" value="${esc(existing?.familyAadharNumber || '')}" /></div>
        <div class="field"><label>Category</label>
          <select name="tenantCategory">
            ${['BACHELOR', 'FAMILY', 'STUDENT', 'WORKING'].map((c) => `<option value="${c}" ${existing?.tenantCategory === c ? 'selected' : ''}>${c}</option>`).join('')}
          </select>
        </div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-renter" type="submit">${existing ? 'Save Changes' : 'Add Renter'}</button>`
    );
  }

  if (modal.type === 'generate-bill') {
    const selectedRenter = renters.find((r) => Number(r.id) === Number(modal.payload?.id)) || renters[0];
    return wrapModal(
      bi('Generate Monthly Bill', 'मासिक बिल बनाएं', lang),
      renters.length === 0
        ? `<p>Add an active renter first before generating a bill.</p>`
        : `<form id="form-bill" class="form-grid">
            <div class="field full"><label>Select Tenant *</label>
              <select name="renterId" id="bill-renter-select">
                ${renters.map((r) => `<option value="${r.id}" ${Number(r.id) === Number(selectedRenter?.id) ? 'selected' : ''}>${esc(r.fullName)} — Room ${esc(r.roomNumber)}</option>`).join('')}
              </select>
            </div>
            <div class="field"><label>Billing Month *</label><input name="billMonthYear" required value="${esc(currentMonthYear())}" /></div>
            <div class="field"><label>Rent Amount (₹)</label><input name="rentAmount" type="number" min="0" value="${Number(selectedRenter?.monthlyRent || 0)}" /></div>
            <div class="field"><label>Previous Meter</label><input name="previousElectricityMeter" type="number" step="0.1" value="${Number(selectedRenter?.initialElectricityMeter || 0)}" /></div>
            <div class="field"><label>Current Meter</label><input name="currentElectricityMeter" type="number" step="0.1" value="${Number(selectedRenter?.initialElectricityMeter || 0)}" /></div>
            <div class="field"><label>Unit Rate (₹)</label><input name="unitRate" type="number" step="0.5" value="${Number(selectedRenter?.electricityUnitRate || 10)}" /></div>
            <div class="field"><label>Water Charge (₹)</label><input name="waterCharge" type="number" min="0" value="${Number(selectedRenter?.fixedWaterCharge || 0)}" /></div>
            <div class="field"><label>Other Charge (₹)</label><input name="otherCharge" type="number" min="0" value="0" /></div>
            <div class="field"><label>Other Note</label><input name="otherNote" placeholder="Optional note" /></div>
          </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       ${renters.length ? `<button class="btn btn-primary" form="form-bill" type="submit">Create Bill</button>` : ''}`
    );
  }

  if (modal.type === 'collect-payment') {
    const renter = renters.find((r) => Number(r.id) === Number(modal.payload?.id)) || renters[0];
    const openBills = bills.filter((b) => Number(b.renterId) === Number(renter?.id) && b.status !== 'PAID');
    const preBill = openBills.find((b) => Number(b.id) === Number(modal.payload?.billId)) || openBills[0] || null;
    const suggestedAmt = preBill
      ? Math.max(0, Number(preBill.totalBillAmount || 0) - Number(preBill.paidAmount || 0))
      : Math.max(0, Number(renter?.currentDueBalance || renter?.monthlyRent || 0));

    return wrapModal(
      bi(`Collect Payment — ${renter?.fullName || ''}`, `पेमेंट वसूली — ${renter?.fullName || ''}`, lang),
      `<form id="form-collect-payment" class="form-grid" data-renter-id="${renter?.id || ''}">
        <div class="field full"><label>Apply To Bill (Optional)</label>
          <select name="billId">
            <option value="">General Ledger Payment</option>
            ${openBills.map((b) => `<option value="${b.id}" ${preBill && Number(preBill.id) === Number(b.id) ? 'selected' : ''}>${esc(b.billMonthYear)} — Remaining ${esc(fmtMoney(Number(b.totalBillAmount) - Number(b.paidAmount)))}</option>`).join('')}
          </select>
        </div>
        <div class="field"><label>Amount Paid (₹) *</label><input name="amountPaid" type="number" required min="1" max="500000" step="0.01" value="${suggestedAmt}" /></div>
        <div class="field"><label>Payment Mode</label>
          <select name="paymentMode">
            <option value="UPI">UPI</option>
            <option value="CASH">Cash</option>
            <option value="BANK_TRANSFER">Bank Transfer</option>
            <option value="CHEQUE">Cheque</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
        <div class="field"><label>Transaction Ref / UTR</label><input name="transactionRef" placeholder="Optional" /></div>
        <div class="field"><label>Remarks</label><input name="remarks" placeholder="Monthly rent" /></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-collect-payment" type="submit">Record Payment</button>`
    );
  }

  if (modal.type === 'renter-ledger') {
    const renter = renters.find((r) => Number(r.id) === Number(modal.payload?.id));
    if (!renter) return '';
    const rBills = bills.filter((b) => Number(b.renterId) === Number(renter.id));
    const rPayments = payments.filter((p) => Number(p.renterId) === Number(renter.id));
    const ag = agreements[Number(renter.id)];

    return wrapModal(
      `${renter.fullName} — Room ${renter.roomNumber}`,
      `
        <div class="entity-metrics">
          <div class="metric-cell"><label>Current Due</label><strong style="color:var(--due-text);">${esc(fmtMoney(renter.currentDueBalance))}</strong></div>
          <div class="metric-cell"><label>Monthly Rent</label><strong>${esc(fmtMoney(renter.monthlyRent))}</strong></div>
          <div class="metric-cell"><label>Security Paid</label><strong>${esc(fmtMoney(renter.securityPaid))}</strong></div>
        </div>

        <div class="card">
          <div class="entity-head">
            <div>
              <div class="entity-title">Rent Agreement (PDF)</div>
              <div class="entity-sub">${ag ? `${esc(ag.fileName)} • ${ag.renterAcknowledged ? 'Acknowledged by Tenant' : 'Pending Tenant Acknowledgement'}` : 'No agreement uploaded yet'}</div>
            </div>
            ${ag ? `
              <div style="display:flex;gap:6px;">
                <button class="btn btn-blue btn-sm" data-action="view-agreement-pdf" data-renter-id="${renter.id}">Open PDF</button>
                <button class="btn btn-danger btn-sm" data-action="delete-agreement" data-renter-id="${renter.id}">Delete</button>
              </div>
            ` : ''}
          </div>
          <form id="form-upload-agreement" data-renter-id="${renter.id}" class="form-grid" style="margin-top:12px;">
            <div class="field full"><label>Upload Agreement PDF (max ~600 KB)</label><input name="pdfFile" type="file" accept="application/pdf" required /></div>
            <div class="field"><label>Start Date</label><input name="startDate" type="date" value="${esc(ag?.startDate || todayIsoDate())}" /></div>
            <div class="field"><label>End Date</label><input name="endDate" type="date" value="${esc(ag?.endDate || '')}" /></div>
            <div class="field full"><button class="btn btn-primary btn-sm" type="submit">Upload & Sync Agreement</button></div>
          </form>
        </div>

        <div>
          <h4 style="margin-bottom:8px;">Recent Bills (${rBills.length})</h4>
          ${rBills.length === 0 ? '<p style="font-size:13px;color:var(--text-muted);">No bills yet.</p>' : rBills.slice(0, 8).map((b) => `
            <div style="display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px solid var(--border-light);font-size:13px;">
              <span>${esc(b.billMonthYear)}</span>
              <span><strong>${esc(fmtMoney(b.totalBillAmount))}</strong> (${esc(b.status)})</span>
            </div>
          `).join('')}
        </div>

        <div>
          <h4 style="margin-bottom:8px;">Recent Payments (${rPayments.length})</h4>
          ${rPayments.length === 0 ? '<p style="font-size:13px;color:var(--text-muted);">No payments yet.</p>' : rPayments.slice(0, 8).map((p) => `
            <div style="display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px solid var(--border-light);font-size:13px;">
              <span>${esc(p.paymentDateFormatted || fmtDate(p.paymentDate))} • ${esc(p.paymentMode)}</span>
              <strong style="color:var(--paid-text);">${esc(fmtMoney(p.amountPaid))}</strong>
            </div>
          `).join('')}
        </div>
      `,
      `<button class="btn btn-danger" data-action="archive-renter" data-id="${renter.id}">Checkout & Move to Past Tenants</button>
       <button class="btn btn-secondary" data-action="close-modal">Close</button>`,
      true
    );
  }

  if (modal.type === 'approve-join') {
    const req = joinRequests.find((j) => j.requestId === modal.payload?.id);
    if (!req) return '';
    return wrapModal(
      `Approve Join Request — ${req.renterName}`,
      `<form id="form-approve-join" class="form-grid" data-request-id="${esc(req.requestId)}">
        <div class="field full"><label>Link to Existing Renter (Optional)</label>
          <select name="existingRenterId">
            <option value="">Create New Renter Profile</option>
            ${renters.filter((r) => !r.linkedRenterUid).map((r) => `<option value="${r.id}">${esc(r.fullName)} — Room ${esc(r.roomNumber)}</option>`).join('')}
          </select>
        </div>
        <div class="field"><label>Assign Room Number *</label>
          <input name="roomNumber" required list="vacant-rooms-dl" value="${esc(req.requestedRoom || '')}" placeholder="e.g. 102" />
          <datalist id="vacant-rooms-dl">${rooms.map((rm) => `<option value="${esc(rm.roomNumber)}"></option>`).join('')}</datalist>
        </div>
        <div class="field"><label>Monthly Rent (₹)</label><input name="monthlyRent" type="number" min="0" value="5000" /></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-approve-join" type="submit">Approve & Link Tenant</button>`
    );
  }

  if (modal.type === 'add-expense') {
    return wrapModal(
      bi('Add Property Expense', 'प्रॉपर्टी खर्च जोड़ें', lang),
      `<form id="form-expense" class="form-grid">
        <div class="field"><label>Category *</label>
          <select name="category">
            <option value="Maintenance">Maintenance</option>
            <option value="Electricity Bill">Electricity Bill</option>
            <option value="Water Supply">Water Supply</option>
            <option value="Plumbing / Repair">Plumbing / Repair</option>
            <option value="Cleaning">Cleaning</option>
            <option value="Other">Other</option>
          </select>
        </div>
        <div class="field"><label>Amount (₹) *</label><input name="amount" type="number" required min="1" /></div>
        <div class="field full"><label>Notes</label><textarea name="notes" placeholder="Details about expense..."></textarea></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-expense" type="submit">Save Expense</button>`
    );
  }

  if (modal.type === 'reply-issue') {
    const issue = issues.find((i) => i.issueId === modal.payload?.id);
    if (!issue) return '';
    return wrapModal(
      `Update Issue — ${issue.title}`,
      `<form id="form-reply-issue" class="form-grid" data-issue-id="${esc(issue.issueId)}">
        <div class="field full"><label>Status</label>
          <select name="status">
            <option value="OPEN" ${issue.status === 'OPEN' ? 'selected' : ''}>OPEN</option>
            <option value="IN_PROGRESS" ${issue.status === 'IN_PROGRESS' ? 'selected' : ''}>IN PROGRESS</option>
            <option value="RESOLVED" ${issue.status === 'RESOLVED' ? 'selected' : ''}>RESOLVED</option>
          </select>
        </div>
        <div class="field full"><label>Owner Reply</label><textarea name="ownerReply" placeholder="Update tenant on repair status...">${esc(issue.ownerReply || '')}</textarea></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-reply-issue" type="submit">Save Update</button>`
    );
  }

  if (modal.type === 'send-notice') {
    return wrapModal(
      bi('Send Notice to Tenants', 'किरायेदारों को सूचना भेजें', lang),
      `<form id="form-notice" class="form-grid">
        <div class="field full"><label>Title *</label><input name="title" required placeholder="e.g. Water Tank Cleaning Tomorrow" /></div>
        <div class="field"><label>Priority</label>
          <select name="priority">
            <option value="GENERAL">General</option>
            <option value="IMPORTANT">Important</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>
        <div class="field"><label>Target Audience</label>
          <select name="targetRenterId">
            <option value="ALL">All Active Tenants</option>
            ${renters.map((r) => `<option value="${r.id}">${esc(r.fullName)} (Room ${esc(r.roomNumber)})</option>`).join('')}
          </select>
        </div>
        <div class="field full"><label>Message *</label><textarea name="message" required placeholder="Write announcement details..."></textarea></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-notice" type="submit">Publish Notice</button>`
    );
  }

  if (modal.type === 'profile-upi') {
    const p = store.profile || {};
    return wrapModal(
      bi('Profile & UPI', 'प्रोफ़ाइल और UPI', lang),
      `<form id="form-owner-profile" class="form-grid">
        <div class="field full"><label>Owner Display Name *</label><input name="ownerName" required value="${esc(p.ownerName || store.user?.displayName || '')}" /></div>
        <div class="field"><label>Phone Number</label><input name="ownerPhone" value="${esc(p.ownerPhone || '')}" /></div>
        <div class="field"><label>UPI ID (for Tenant Payments)</label><input name="upiId" value="${esc(p.upiId || '')}" placeholder="name@upi" /></div>
      </form>`,
      `<button class="btn btn-secondary" data-action="close-modal">Cancel</button>
       <button class="btn btn-primary" form="form-owner-profile" type="submit">Save Profile</button>`
    );
  }

  if (modal.type === 'property-info') {
    const p = store.profile || {};
    return wrapModal(
      bi('Property Info & Code', 'प्रॉपर्टी जानकारी और कोड', lang),
      `
        <div class="info-banner emerald" style="justify-content:space-between;align-items:center;">
          <div>
            <div style="font-size:11px;font-weight:700;text-transform:uppercase;">Your Unique Property Code</div>
            <div style="font-size:24px;font-weight:800;letter-spacing:0.08em;">${esc(p.propertyCode || 'Generating...')}</div>
          </div>
          <div style="display:flex;gap:6px;">
            <button class="btn btn-secondary btn-sm" data-action="copy-property-code">Copy</button>
            <button class="btn btn-amber btn-sm" data-action="regenerate-property-code">Regenerate</button>
          </div>
        </div>
        <form id="form-property-info" class="form-grid">
          <div class="field full"><label>Property Name / Title</label><input name="propertyTitle" value="${esc(p.propertyTitle || '')}" placeholder="e.g. Sai Residency PG" /></div>
          <div class="field full"><label>Street Address</label><input name="propertyAddress" value="${esc(p.propertyAddress || '')}" /></div>
          <div class="field"><label>Landmark</label><input name="propertyLandmark" value="${esc(p.propertyLandmark || '')}" /></div>
          <div class="field"><label>City</label><input name="propertyCity" value="${esc(p.propertyCity || '')}" /></div>
          <div class="field"><label>Pincode</label><input name="propertyPincode" value="${esc(p.propertyPincode || '')}" /></div>
          <div class="field"><label>Public Contact Phone</label><input name="propertyContactPhone" value="${esc(p.propertyContactPhone || p.ownerPhone || '')}" /></div>
          <div class="field"><label>List Vacant Rooms Publicly</label>
            <select name="isPubliclyListed">
              <option value="true" ${p.isPubliclyListed ? 'selected' : ''}>Yes — Visible in Nearby Search</option>
              <option value="false" ${!p.isPubliclyListed ? 'selected' : ''}>No — Private</option>
            </select>
          </div>
          <div class="field"><label>Show Contact Phone on Listing</label>
            <select name="allowPublicContact">
              <option value="true" ${p.allowPublicContact ? 'selected' : ''}>Yes</option>
              <option value="false" ${!p.allowPublicContact ? 'selected' : ''}>No</option>
            </select>
          </div>
        </form>
      `,
      `<button class="btn btn-secondary" data-action="close-modal">Close</button>
       <button class="btn btn-primary" form="form-property-info" type="submit">Save Property Info</button>`,
      true
    );
  }

  if (modal.type === 'renters-data') {
    return wrapModal(
      bi('Renters Data — Past Tenants & Export', 'किरायेदार डेटा — पुराने किरायेदार और एक्सपोर्ट', lang),
      `
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button class="btn btn-primary btn-sm" data-action="export-csv" data-kind="renters"><span class="material-symbols-rounded">download</span> Export Renters CSV</button>
          <button class="btn btn-blue btn-sm" data-action="export-csv" data-kind="bills"><span class="material-symbols-rounded">download</span> Export Bills CSV</button>
          <button class="btn btn-secondary btn-sm" data-action="export-csv" data-kind="payments"><span class="material-symbols-rounded">download</span> Export Payments CSV</button>
          <button class="btn btn-amber btn-sm" data-action="export-csv" data-kind="expenses"><span class="material-symbols-rounded">download</span> Export Expenses CSV</button>
        </div>
        <h4 style="margin-top:8px;">Past Tenants (${pastRenters.length})</h4>
        ${pastRenters.length === 0 ? '<p style="font-size:13px;color:var(--text-muted);">No past tenants archived yet.</p>' : `
          <div class="list-stack">
            ${pastRenters.map((pt) => `
              <div class="entity-card">
                <div class="entity-head">
                  <div>
                    <div class="entity-title">${esc(pt.name)} • Room ${esc(pt.roomNumber)}</div>
                    <div class="entity-sub">${esc(pt.mobileNumber || '')} • ${esc(pt.startDate || '?')} → ${esc(pt.endDate || fmtDate(pt.endedDateMs))}</div>
                  </div>
                  <div style="display:flex;align-items:center;gap:8px;">
                    ${statusPill(fmtMoney(pt.totalRentIncludingElectricity), 'paid')}
                    <button class="btn btn-danger btn-sm" data-action="delete-past-renter" data-id="${pt.id}">✕</button>
                  </div>
                </div>
              </div>
            `).join('')}
          </div>
        `}
      `,
      `<button class="btn btn-secondary" data-action="close-modal">Close</button>`,
      true
    );
  }

  if (modal.type === 'settings') {
    return wrapModal(
      bi('Settings', 'सेटिंग्स', lang),
      `
        <div class="card">
          <div class="entity-head">
            <div>
              <div class="entity-title">App Language / भाषा</div>
              <div class="entity-sub">Syncs with your account preferences</div>
            </div>
            <div style="display:flex;gap:6px;">
              <button class="btn btn-sm ${lang === 'EN' ? 'btn-primary' : 'btn-secondary'}" data-action="set-lang" data-lang="EN">English</button>
              <button class="btn btn-sm ${lang === 'HI' ? 'btn-primary' : 'btn-secondary'}" data-action="set-lang" data-lang="HI">हिन्दी</button>
            </div>
          </div>
        </div>
        <div class="info-banner blue">
          <span class="material-symbols-rounded">cloud_done</span>
          <div><strong>Cloud Sync Active:</strong> Connected live to Firebase Firestore (<code>room-rent-ddfc8</code>) — same database as your Android app.</div>
        </div>
        <div class="card" style="border-color:var(--due-border);">
          <div class="entity-title" style="color:var(--due-text);margin-bottom:6px;">Danger Zone</div>
          <p style="font-size:13px;color:var(--text-secondary);margin-bottom:12px;">Permanently delete all your Owner cloud records (rooms, renters, bills, payments, notices) from Firestore.</p>
          <button class="btn btn-danger btn-sm" data-action="delete-account-data">Delete All Cloud Account Data</button>
        </div>
      `,
      `<button class="btn btn-secondary" data-action="close-modal">Close</button>`
    );
  }

  return '';
}
