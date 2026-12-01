import { esc, fmtDateTime } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { unseenDot, statusPill, emptyState } from '../components/ui.js';

export function renderRenterComms(store, unseen) {
  const lang = store.language;
  const sub = store.renterCommsSubTab;
  const { notices, issues } = store.renter;

  let body = '';
  if (sub === 0) {
    body = notices.length === 0
      ? emptyState({ icon: 'campaign', title: bi('No notices from your owner', 'मकान मालिक से कोई सूचना नहीं है', lang) })
      : `<div class="list-stack">${notices.map((n) => `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(n.title)}</div>
                <div class="entity-sub">${esc(n.ownerName || 'Landlord')} • ${esc(fmtDateTime(n.createdAt))}</div>
              </div>
              ${statusPill(n.priority, n.priority === 'URGENT' ? 'due' : n.priority === 'IMPORTANT' ? 'amber' : 'blue')}
            </div>
            <p style="font-size:13.5px;color:var(--text-secondary);white-space:pre-wrap;">${esc(n.message)}</p>
          </div>
        `).join('')}</div>`;
  } else {
    body = `
      <div style="margin-bottom:12px;display:flex;justify-content:flex-end;">
        <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="renter-raise-issue">
          <span class="material-symbols-rounded">add_alert</span> ${esc(bi('Raise Issue', 'शिकायत दर्ज करें', lang))}
        </button>
      </div>
      ${issues.length === 0
        ? emptyState({ icon: 'build', title: bi('No maintenance issues raised', 'कोई शिकायत दर्ज नहीं की गई', lang) })
        : `<div class="list-stack">${issues.map((i) => {
          const pillVar = i.status === 'RESOLVED' ? 'paid' : i.status === 'IN_PROGRESS' ? 'blue' : 'due';
          return `
            <div class="entity-card">
              <div class="entity-head">
                <div>
                  <div class="entity-title">${esc(i.title)}</div>
                  <div class="entity-sub">${esc(i.category)} • ${esc(fmtDateTime(i.updatedAt || i.createdAt))}</div>
                </div>
                <div style="display:flex;gap:6px;">
                  ${i.urgency === 'URGENT' ? statusPill('URGENT', 'due') : ''}
                  ${statusPill(i.status, pillVar)}
                </div>
              </div>
              ${i.description ? `<p style="font-size:13.5px;color:var(--text-secondary);">${esc(i.description)}</p>` : ''}
              ${i.ownerReply ? `<div class="info-banner emerald"><strong>Owner Reply:</strong> ${esc(i.ownerReply)}</div>` : ''}
              ${i.status === 'OPEN' ? `
                <div class="entity-actions">
                  <button class="btn btn-danger btn-sm" data-action="cancel-renter-issue" data-id="${esc(i.issueId)}">Cancel Open Issue</button>
                </div>
              ` : ''}
            </div>
          `;
        }).join('')}</div>`}
    `;
  }

  return `
    <div class="section-head">
      <div style="display:flex;align-items:center;gap:10px;">
        <button class="btn btn-secondary btn-sm" data-action="nav-renter" data-tab="HOME"><span class="material-symbols-rounded">arrow_back</span></button>
        <h2>${esc(bi('Notices & Support', 'सूचनाएं और सहायता', lang))}</h2>
      </div>
    </div>
    <div class="subtab-row">
      <button class="chip ${sub === 0 ? 'active' : ''}" data-action="set-renter-comms-subtab" data-subtab="0">
        ${esc(bi(`Notices (${notices.length})`, `सूचनाएं (${notices.length})`, lang))}
        ${unseenDot(unseen.hasUnseenNotices, true)}
      </button>
      <button class="chip ${sub === 1 ? 'active' : ''}" data-action="set-renter-comms-subtab" data-subtab="1">
        ${esc(bi(`My Issues (${issues.length})`, `मेरी शिकायतें (${issues.length})`, lang))}
        ${unseenDot(unseen.hasUnseenIssues, true)}
      </button>
    </div>
    ${body}
  `;
}
