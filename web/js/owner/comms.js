import { esc, fmtDateTime } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { unseenDot, statusPill, emptyState } from '../components/ui.js';

export function renderOwnerComms(store, unseen) {
  const lang = store.language;
  const sub = store.ownerCommsSubTab;
  const { issues, notices } = store.owner;
  const issueFilter = store.ownerIssueFilter;

  const openCount = issues.filter((i) => i.status !== 'RESOLVED').length;
  const filteredIssues = issues.filter((i) => (issueFilter === 'ALL' ? true : i.status === issueFilter));

  let body = '';
  if (sub === 0) {
    body = `
      <div class="chip-row">
        ${['ALL', 'OPEN', 'IN_PROGRESS', 'RESOLVED'].map((f) => `
          <button class="chip ${issueFilter === f ? 'active' : ''}" data-action="set-owner-issue-filter" data-filter="${f}">
            ${esc(f.replace('_', ' '))}
          </button>
        `).join('')}
      </div>
      ${filteredIssues.length === 0
        ? emptyState({ icon: 'task_alt', title: bi('No maintenance issues here', 'यहाँ कोई शिकायत नहीं है', lang) })
        : `<div class="list-stack">${filteredIssues.map((i) => {
          const pillVar = i.status === 'RESOLVED' ? 'paid' : i.status === 'IN_PROGRESS' ? 'blue' : 'due';
          return `
            <div class="entity-card">
              <div class="entity-head">
                <div>
                  <div class="entity-title">${esc(i.title)}</div>
                  <div class="entity-sub">${esc(i.renterName)} • Room ${esc(i.roomNumber)} • ${esc(i.category)} • ${esc(fmtDateTime(i.updatedAt || i.createdAt))}</div>
                </div>
                <div style="display:flex;gap:6px;flex-wrap:wrap;">
                  ${i.urgency === 'URGENT' ? statusPill('URGENT', 'due') : ''}
                  ${statusPill(i.status, pillVar)}
                </div>
              </div>
              ${i.description ? `<p style="font-size:13.5px;color:var(--text-secondary);">${esc(i.description)}</p>` : ''}
              ${i.photoBase64 ? `<img class="photo-thumb" src="${i.photoBase64.startsWith('data:') ? esc(i.photoBase64) : `data:image/jpeg;base64,${esc(i.photoBase64)}`}" alt="Issue photo" />` : ''}
              ${i.ownerReply ? `<div class="info-banner emerald"><strong>Your Reply:</strong> ${esc(i.ownerReply)}</div>` : ''}
              <div class="entity-actions">
                <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="reply-issue" data-id="${esc(i.issueId)}">
                  <span class="material-symbols-rounded">reply</span> ${esc(bi('Reply / Update Status', 'जवाब दें / स्टेटस बदलें', lang))}
                </button>
              </div>
            </div>
          `;
        }).join('')}</div>`}
    `;
  } else {
    body = `
      <div style="margin-bottom:12px;display:flex;justify-content:flex-end;">
        <button class="btn btn-primary btn-sm" data-action="open-modal" data-modal="send-notice">
          <span class="material-symbols-rounded">campaign</span> ${esc(bi('Send Notice', 'नई सूचना भेजें', lang))}
        </button>
      </div>
      ${notices.length === 0
        ? emptyState({ icon: 'campaign', title: bi('No notices sent yet', 'अभी कोई सूचना नहीं भेजी गई', lang) })
        : `<div class="list-stack">${notices.map((n) => `
          <div class="entity-card">
            <div class="entity-head">
              <div>
                <div class="entity-title">${esc(n.title)}</div>
                <div class="entity-sub">
                  ${n.targetType === 'PERSONAL' ? `To: ${esc(n.targetRenterName)} (Room ${esc(n.targetRoomNumber)})` : 'Broadcast to All Active Tenants'}
                  • ${esc(fmtDateTime(n.createdAt))}
                </div>
              </div>
              <div style="display:flex;gap:6px;align-items:center;">
                ${statusPill(n.priority, n.priority === 'URGENT' ? 'due' : n.priority === 'IMPORTANT' ? 'amber' : 'blue')}
                <button class="btn btn-danger btn-sm" data-action="delete-notice" data-id="${esc(n.noticeId)}"><span class="material-symbols-rounded">delete</span></button>
              </div>
            </div>
            <p style="font-size:13.5px;color:var(--text-secondary);white-space:pre-wrap;">${esc(n.message)}</p>
          </div>
        `).join('')}</div>`}
    `;
  }

  return `
    <div class="section-head">
      <div style="display:flex;align-items:center;gap:10px;">
        <button class="btn btn-secondary btn-sm" data-action="nav-owner" data-tab="DASHBOARD">
          <span class="material-symbols-rounded">arrow_back</span>
        </button>
        <h2>${esc(bi('Issues & Notice Board', 'शिकायतें और सूचना बोर्ड', lang))}</h2>
      </div>
    </div>
    <div class="subtab-row">
      <button class="chip ${sub === 0 ? 'active' : ''}" data-action="set-owner-comms-subtab" data-subtab="0">
        ${esc(bi(`Issues (${openCount})`, `शिकायतें (${openCount})`, lang))}
        ${unseenDot(unseen.hasUnseenIssues, true)}
      </button>
      <button class="chip ${sub === 1 ? 'active' : ''}" data-action="set-owner-comms-subtab" data-subtab="1">
        ${esc(bi(`Notices (${notices.length})`, `सूचनाएं (${notices.length})`, lang))}
        ${unseenDot(unseen.hasUnseenNotices, true)}
      </button>
    </div>
    ${body}
  `;
}
