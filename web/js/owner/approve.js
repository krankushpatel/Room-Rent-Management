import { esc, fmtMoney, fmtDateTime } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { unseenDot, countBadge, statusPill, emptyState } from '../components/ui.js';

export function renderOwnerApprove(store, unseen) {
  const lang = store.language;
  const subTab = store.ownerApproveSubTab;
  const pendingMeters = store.owner.meterSubmissions.filter((m) => m.status === 'PENDING' || m.status === 'PROCESSING');
  const pendingJoins = store.owner.joinRequests.filter((j) => j.status === 'PENDING');
  const pendingVacates = store.owner.vacateRequests.filter((v) => v.status === 'PENDING');

  const tabs = [
    { idx: 0, label: bi('Meter Bills', 'मीटर बिल', lang), count: pendingMeters.length, dot: unseen.hasUnseenMeterSubs },
    { idx: 1, label: bi('New Renters', 'नए किरायेदार', lang), count: pendingJoins.length, dot: unseen.hasUnseenJoinReqs },
    { idx: 2, label: bi('Vacate', 'खाली नोटिस', lang), count: pendingVacates.length, dot: unseen.hasUnseenVacateReqs }
  ];

  let body = '';
  if (subTab === 0) {
    body = pendingMeters.length === 0
      ? emptyState({ icon: 'electric_meter', title: bi('No pending meter submissions', 'कोई पेंडिंग मीटर रीडिंग नहीं है', lang) })
      : `<div class="list-stack">${pendingMeters.map((m) => `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(m.renterName)} • Room ${esc(m.roomNumber)}</div>
                <div class="entity-sub">${esc(m.billMonthYear)} • ${esc(fmtDateTime(m.createdAt))}</div>
              </div>
              ${statusPill(m.status, 'amber')}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>Reading</label><strong>${Number(m.previousReading || 0)} → ${Number(m.currentReading || 0)}</strong></div>
              <div class="metric-cell"><label>Electricity</label><strong>${esc(fmtMoney(m.calculatedElectricityCost))}</strong></div>
              <div class="metric-cell"><label>Est. Total</label><strong>${esc(fmtMoney(m.estimatedTotal))}</strong></div>
            </div>
            ${m.note ? `<p style="font-size:13px;color:var(--text-secondary);">Note: ${esc(m.note)}</p>` : ''}
            ${m.meterPhotoBase64 ? `<img class="photo-thumb" src="${m.meterPhotoBase64.startsWith('data:') ? esc(m.meterPhotoBase64) : `data:image/jpeg;base64,${esc(m.meterPhotoBase64)}`}" alt="Meter photo" />` : ''}
            <div class="entity-actions">
              <button class="btn btn-primary btn-sm" data-action="approve-meter" data-id="${esc(m.submissionId)}">
                <span class="material-symbols-rounded">check_circle</span> ${esc(bi('Approve & Generate Bill', 'अप्रूव करें और बिल बनाएं', lang))}
              </button>
              <button class="btn btn-danger btn-sm" data-action="reject-meter" data-id="${esc(m.submissionId)}">
                <span class="material-symbols-rounded">cancel</span> ${esc(bi('Reject', 'रिजेक्ट', lang))}
              </button>
            </div>
          </div>
        `).join('')}</div>`;
  } else if (subTab === 1) {
    body = pendingJoins.length === 0
      ? emptyState({ icon: 'how_to_reg', title: bi('No pending join requests', 'कोई नया जॉइन अनुरोध नहीं है', lang) })
      : `<div class="list-stack">${pendingJoins.map((j) => `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(j.renterName)}</div>
                <div class="entity-sub">${esc(j.renterEmail || '')} • ${esc(j.renterPhone || 'No phone')} • ${esc(fmtDateTime(j.createdAt))}</div>
              </div>
              ${statusPill(j.requestedRoom ? `Room ${j.requestedRoom}` : 'NEW', 'blue')}
            </div>
            <div class="entity-actions">
              <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="approve-join" data-id="${esc(j.requestId)}">
                <span class="material-symbols-rounded">check_circle</span> ${esc(bi('Review & Approve', 'जांचें और अप्रूव करें', lang))}
              </button>
              <button class="btn btn-danger btn-sm" data-action="reject-join" data-id="${esc(j.requestId)}">
                <span class="material-symbols-rounded">cancel</span> ${esc(bi('Reject', 'रिजेक्ट', lang))}
              </button>
            </div>
          </div>
        `).join('')}</div>`;
  } else {
    body = pendingVacates.length === 0
      ? emptyState({ icon: 'moving', title: bi('No pending vacate notices', 'कोई खाली करने का नोटिस नहीं है', lang) })
      : `<div class="list-stack">${pendingVacates.map((v) => `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(v.renterName)} • Room ${esc(v.roomNumber)}</div>
                <div class="entity-sub">${esc(bi('Move-out Date:', 'खाली करने की तारीख:', lang))} <strong>${esc(v.requestedMoveOutDate)}</strong> • ${esc(fmtDateTime(v.createdAt))}</div>
              </div>
              ${statusPill('VACATE NOTICE', 'due')}
            </div>
            <div class="entity-metrics">
              <div class="metric-cell"><label>Pending Due</label><strong>${esc(fmtMoney(v.pendingDueSnapshot))}</strong></div>
              <div class="metric-cell"><label>Security Paid</label><strong>${esc(fmtMoney(v.securityPaidSnapshot))}</strong></div>
              <div class="metric-cell"><label>Net Refund</label><strong>${esc(fmtMoney(Math.max(0, Number(v.securityPaidSnapshot || 0) - Number(v.pendingDueSnapshot || 0))))}</strong></div>
            </div>
            ${v.reason ? `<p style="font-size:13px;color:var(--text-secondary);">Reason: ${esc(v.reason)}</p>` : ''}
            <div class="entity-actions">
              <button class="btn btn-primary btn-sm" data-action="approve-vacate" data-id="${esc(v.requestId)}">
                <span class="material-symbols-rounded">check_circle</span> ${esc(bi('Approve & Checkout', 'अप्रूव और चेकआउट', lang))}
              </button>
              <button class="btn btn-danger btn-sm" data-action="decline-vacate" data-id="${esc(v.requestId)}">
                <span class="material-symbols-rounded">cancel</span> ${esc(bi('Decline', 'अस्वीकार', lang))}
              </button>
            </div>
          </div>
        `).join('')}</div>`;
  }

  return `
    <div class="section-head">
      <h2>${esc(bi('Approval Center', 'अप्रूवल सेंटर', lang))}</h2>
    </div>
    <div class="subtab-row">
      ${tabs.map((tb) => `
        <button class="chip ${subTab === tb.idx ? 'active' : ''}" data-action="set-approve-subtab" data-subtab="${tb.idx}">
          ${esc(tb.label)}
          ${countBadge(tb.count)}
          ${unseenDot(tb.dot, true)}
        </button>
      `).join('')}
    </div>
    ${body}
  `;
}
