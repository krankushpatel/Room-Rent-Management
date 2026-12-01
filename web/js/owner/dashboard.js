import { esc, fmtMoney } from '../utils/format.js';
import { t, bi } from '../utils/i18n.js';
import { unseenDot, countBadge } from '../components/ui.js';

export function renderOwnerDashboard(store, unseen) {
  const lang = store.language;
  const { rooms, renters, payments, issues, notices } = store.owner;

  const totalRooms = rooms.length;
  const occupiedRooms = rooms.filter((r) => r.isOccupied).length;
  const vacantRooms = Math.max(0, totalRooms - occupiedRooms);
  const totalDue = renters.reduce((sum, r) => sum + Math.max(0, Number(r.currentDueBalance || 0)), 0);

  const now = new Date();
  const thisMonthCollected = payments
    .filter((p) => {
      const d = new Date(Number(p.paymentDate || 0));
      return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear();
    })
    .reduce((sum, p) => sum + Number(p.amountPaid || 0), 0);

  const totalMonthlyExpected = renters.reduce((sum, r) => sum + Number(r.monthlyRent || 0), 0);
  const openIssues = issues.filter((i) => i.status !== 'RESOLVED').length;
  const propertyCode = store.profile?.propertyCode || '—';

  return `
    <div class="kpi-hero">
      <div class="kpi-hero-top">
        <div>
          <div class="kpi-hero-label">${esc(bi('Collected This Month', 'इस महीने की वसूली', lang))}</div>
          <div class="kpi-hero-amount">${esc(fmtMoney(thisMonthCollected))}</div>
        </div>
        <div style="text-align:right;">
          <div class="kpi-hero-label">${esc(bi('Property Code', 'प्रॉपर्टी कोड', lang))}</div>
          <div style="font-size:18px;font-weight:800;letter-spacing:0.06em;margin-top:4px;">${esc(propertyCode)}</div>
        </div>
      </div>
      <div class="kpi-hero-meta">
        <div>
          <div class="kpi-mini-label">${esc(bi('Active Renters', 'सक्रिय किरायेदार', lang))}</div>
          <div class="kpi-mini-val">${renters.length}</div>
        </div>
        <div>
          <div class="kpi-mini-label">${esc(bi('Expected Rent / Mo', 'मासिक अपेक्षित किराया', lang))}</div>
          <div class="kpi-mini-val">${esc(fmtMoney(totalMonthlyExpected))}</div>
        </div>
        <div>
          <div class="kpi-mini-label">${esc(bi('Pending Due', 'कुल बकाया', lang))}</div>
          <div class="kpi-mini-val">${esc(fmtMoney(totalDue))}</div>
        </div>
      </div>
    </div>

    <!-- 2x2 Interactive Stat Grid (Clicking navigates directly to filtered Renters view) -->
    <div class="stat-grid-2x2">
      <button class="stat-tile" data-action="dash-stat-nav" data-filter="ROOMS">
        <div class="stat-tile-head">
          <div class="stat-icon-box blue"><span class="material-symbols-rounded">meeting_room</span></div>
          <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">arrow_forward</span>
        </div>
        <div>
          <div class="stat-tile-val">${totalRooms}</div>
          <div class="stat-tile-label">${esc(t('totalRooms', lang))}</div>
        </div>
      </button>

      <button class="stat-tile" data-action="dash-stat-nav" data-filter="ALL">
        <div class="stat-tile-head">
          <div class="stat-icon-box green"><span class="material-symbols-rounded">person_check</span></div>
          <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">arrow_forward</span>
        </div>
        <div>
          <div class="stat-tile-val">${occupiedRooms}</div>
          <div class="stat-tile-label">${esc(t('occupiedRooms', lang))}</div>
        </div>
      </button>

      <button class="stat-tile" data-action="dash-stat-nav" data-filter="VACANT">
        <div class="stat-tile-head">
          <div class="stat-icon-box amber"><span class="material-symbols-rounded">door_open</span></div>
          <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">arrow_forward</span>
        </div>
        <div>
          <div class="stat-tile-val">${vacantRooms}</div>
          <div class="stat-tile-label">${esc(t('vacantRooms', lang))}</div>
        </div>
      </button>

      <button class="stat-tile" data-action="dash-stat-nav" data-filter="DUE">
        <div class="stat-tile-head">
          <div class="stat-icon-box red"><span class="material-symbols-rounded">account_balance_wallet</span></div>
          <span class="material-symbols-rounded" style="color:var(--text-muted);font-size:18px;">arrow_forward</span>
        </div>
        <div>
          <div class="stat-tile-val">${esc(fmtMoney(totalDue))}</div>
          <div class="stat-tile-label">${esc(t('dueRent', lang))}</div>
        </div>
      </button>
    </div>

    <!-- Tenant Issues & Notice Board Quick Cards -->
    <div class="quick-row">
      <button class="quick-card" data-action="open-owner-comms" data-subtab="0">
        <div class="stat-icon-box amber"><span class="material-symbols-rounded">build</span></div>
        <div style="flex:1;min-width:0;">
          <div class="quick-card-title">
            ${esc(t('tenantIssues', lang))}
            ${unseenDot(unseen.hasUnseenIssues, true)}
            ${countBadge(openIssues)}
          </div>
          <div class="quick-card-sub">
            ${esc(bi(`${openIssues} open • ${issues.length} total complaints`, `${openIssues} खुली • कुल ${issues.length} शिकायतें`, lang))}
          </div>
        </div>
        <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
      </button>

      <button class="quick-card" data-action="open-owner-comms" data-subtab="1">
        <div class="stat-icon-box blue"><span class="material-symbols-rounded">campaign</span></div>
        <div style="flex:1;min-width:0;">
          <div class="quick-card-title">
            ${esc(t('noticeBoard', lang))}
            ${unseenDot(unseen.hasUnseenNotices, true)}
          </div>
          <div class="quick-card-sub">
            ${esc(bi(`${notices.length} announcements sent to tenants`, `किरायेदारों को ${notices.length} सूचनाएं भेजी गईं`, lang))}
          </div>
        </div>
        <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
      </button>
    </div>
  `;
}
