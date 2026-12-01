import { esc } from './utils/format.js';
import { t, bi } from './utils/i18n.js';
import { unseenDot, countBadge, renderThemeBar, renderAvatar } from './components/ui.js';
import { renderOwnerDashboard } from './owner/dashboard.js';
import { renderOwnerRenters } from './owner/renters.js';
import { renderOwnerBills } from './owner/bills.js';
import { renderOwnerApprove } from './owner/approve.js';
import { renderOwnerReports } from './owner/reports.js';
import { renderOwnerComms } from './owner/comms.js';
import { renderRenterHome, renderNearbyRooms } from './renter/home.js';
import { renderRenterMeter } from './renter/meter.js';
import { renderRenterBills } from './renter/bills.js';
import { renderRenterComms } from './renter/comms.js';

export function renderOwnerShell(store, unseen) {
  const lang = store.language;
  const tab = store.ownerTab;
  const ownerName = store.profile?.ownerName || store.user?.displayName || 'Property Owner';
  const ownerPhoto = store.profile?.ownerPhoto || store.user?.photoURL || '';
  const pendingApprovalCount =
    store.owner.meterSubmissions.filter((m) => m.status === 'PENDING' || m.status === 'PROCESSING').length +
    store.owner.joinRequests.filter((j) => j.status === 'PENDING').length +
    store.owner.vacateRequests.filter((v) => v.status === 'PENDING').length;
  const openIssues = store.owner.issues.filter((i) => i.status !== 'RESOLVED').length;

  const navTabs = [
    { id: 'DASHBOARD', icon: 'home', label: t('dashboard', lang), dot: unseen.hasUnseenDashboard, badge: 0 },
    { id: 'RENTERS', icon: 'groups', label: t('renters', lang), dot: unseen.hasUnseenRenters, badge: 0 },
    { id: 'BILLS', icon: 'receipt_long', label: t('bills', lang), dot: unseen.hasUnseenBills, badge: 0 },
    { id: 'APPROVE', icon: 'fact_check', label: t('approve', lang), dot: unseen.hasUnseenApprove && pendingApprovalCount === 0, badge: pendingApprovalCount },
    { id: 'REPORTS', icon: 'assessment', label: t('reports', lang), dot: unseen.hasUnseenReports, badge: 0 }
  ];

  let pageHtml = '';
  switch (tab) {
    case 'RENTERS': pageHtml = renderOwnerRenters(store); break;
    case 'BILLS': pageHtml = renderOwnerBills(store); break;
    case 'APPROVE': pageHtml = renderOwnerApprove(store, unseen); break;
    case 'REPORTS': pageHtml = renderOwnerReports(store, unseen); break;
    case 'COMMS': pageHtml = renderOwnerComms(store, unseen); break;
    default: pageHtml = renderOwnerDashboard(store, unseen); break;
  }

  return `
    <div class="app-shell">
      <div class="sidebar-backdrop ${store.drawerOpen ? 'open' : ''}" data-action="close-drawer"></div>
      <aside class="sidebar ${store.drawerOpen ? 'open' : ''}">
        <div class="sidebar-profile">
          ${renderAvatar(ownerName, ownerPhoto)}
          <div class="sidebar-profile-meta">
            <div class="sidebar-profile-name">${esc(ownerName)}</div>
            <div class="sidebar-profile-sub">${esc(store.user?.email || 'Owner')}</div>
          </div>
        </div>

        <div class="sidebar-section-label">${esc(bi('Navigation', 'नेविगेशन', lang))}</div>
        <nav class="nav-list">
          ${navTabs.map((n) => `
            <button class="nav-item ${tab === n.id ? 'active' : ''}" data-action="nav-owner" data-tab="${n.id}">
              <span class="material-symbols-rounded">${n.icon}</span>
              <span class="nav-label">${esc(n.label)} ${unseenDot(n.dot, true)}</span>
              ${countBadge(n.badge)}
            </button>
          `).join('')}
        </nav>

        <!-- Clean 6-Item Owner Drawer + 1-Line Theme Bar Below Settings (Matches Android UX) -->
        <div class="sidebar-section-label">${esc(bi('Owner Menu', 'ओनर मेन्यू', lang))}</div>
        <div class="nav-list">
          <button class="nav-item" data-action="open-modal" data-modal="profile-upi">
            <span class="material-symbols-rounded">account_circle</span>
            <span class="nav-label">${esc(t('profileUpi', lang))}</span>
          </button>
          <button class="nav-item" data-action="open-modal" data-modal="property-info">
            <span class="material-symbols-rounded">domain</span>
            <span class="nav-label">${esc(t('propertyInfo', lang))}</span>
          </button>
          <button class="nav-item ${tab === 'COMMS' ? 'active' : ''}" data-action="open-owner-comms" data-subtab="0">
            <span class="material-symbols-rounded">forum</span>
            <span class="nav-label">${esc(t('issuesNotices', lang))} ${unseenDot(unseen.hasUnseenComms, true)}</span>
            ${countBadge(openIssues)}
          </button>
          <button class="nav-item" data-action="open-modal" data-modal="renters-data">
            <span class="material-symbols-rounded">folder_shared</span>
            <span class="nav-label">${esc(t('rentersData', lang))}</span>
          </button>
          <button class="nav-item" data-action="open-modal" data-modal="settings">
            <span class="material-symbols-rounded">settings</span>
            <span class="nav-label">${esc(t('settings', lang))}</span>
          </button>
        </div>

        ${renderThemeBar(store.themeMode, lang)}

        <div class="nav-list" style="margin-top:auto;padding-bottom:16px;">
          <button class="nav-item danger" data-action="sign-out">
            <span class="material-symbols-rounded">logout</span>
            <span class="nav-label">${esc(t('signOut', lang))}</span>
          </button>
        </div>
      </aside>

      <div class="main-area">
        <header class="topbar">
          <div class="topbar-left">
            <button class="menu-btn" data-action="toggle-drawer" aria-label="Menu">
              <span class="material-symbols-rounded">menu</span>
            </button>
            <div>
              <div class="topbar-title">${esc(t('appName', lang))}</div>
              <div class="topbar-sub">${esc(ownerName)} • ${esc(bi('Owner Portal', 'ओनर पोर्टल', lang))}</div>
            </div>
          </div>
          <div class="topbar-actions">
            <button class="btn btn-secondary btn-sm" data-action="toggle-lang">
              <span class="material-symbols-rounded" style="font-size:17px;">translate</span> ${lang === 'EN' ? 'हिन्दी' : 'EN'}
            </button>
          </div>
        </header>
        <main class="page-container">${pageHtml}</main>
      </div>

      <nav class="bottom-nav">
        ${navTabs.map((n) => `
          <button class="bottom-nav-btn ${tab === n.id ? 'active' : ''}" data-action="nav-owner" data-tab="${n.id}">
            <span class="bottom-nav-icon-wrap">
              <span class="material-symbols-rounded">${n.icon}</span>
              ${n.badge > 0 ? countBadge(n.badge) : unseenDot(n.dot, true)}
            </span>
            <span>${esc(n.label)}</span>
          </button>
        `).join('')}
      </nav>
    </div>
  `;
}

export function renderRenterShell(store, unseen) {
  const lang = store.language;
  const tab = store.renterTab;
  const { linkInfo, linkedRenter, meterSubmissions, bills, notices, issues } = store.renter;
  const isActive = linkInfo?.status === 'ACTIVE';
  const renterName = linkedRenter?.fullName || store.profile?.renterName || store.user?.displayName || 'Renter';
  const renterPhoto = linkedRenter?.photoUri || store.profile?.renterPhoto || store.user?.photoURL || '';

  const pendingMeters = meterSubmissions.filter((m) => m.status === 'PENDING' || m.status === 'PROCESSING').length;
  const unpaidBills = bills.filter((b) => b.status !== 'PAID').length;
  const openIssues = issues.filter((i) => i.status !== 'RESOLVED').length;

  const navTabs = isActive ? [
    { id: 'HOME', icon: 'home', label: t('home', lang), dot: unseen.hasUnseenHome, badge: 0, badgeVar: '' },
    { id: 'METER', icon: 'electric_meter', label: t('meter', lang), dot: unseen.hasUnseenMeter && pendingMeters === 0, badge: pendingMeters, badgeVar: 'blue' },
    { id: 'BILLS', icon: 'receipt_long', label: t('bills', lang), dot: unseen.hasUnseenBills && unpaidBills === 0, badge: unpaidBills, badgeVar: '' }
  ] : [
    { id: 'HOME', icon: 'home', label: t('home', lang), dot: false, badge: 0, badgeVar: '' },
    { id: 'NEARBY', icon: 'location_on', label: bi('Nearby', 'आसपास', lang), dot: false, badge: 0, badgeVar: '' }
  ];

  let pageHtml = '';
  switch (tab) {
    case 'METER': pageHtml = renderRenterMeter(store); break;
    case 'BILLS': pageHtml = renderRenterBills(store); break;
    case 'COMMS': pageHtml = renderRenterComms(store, unseen); break;
    case 'NEARBY': pageHtml = renderNearbyRooms(store); break;
    default: pageHtml = renderRenterHome(store, unseen); break;
  }

  return `
    <div class="app-shell">
      <div class="sidebar-backdrop ${store.drawerOpen ? 'open' : ''}" data-action="close-drawer"></div>
      <aside class="sidebar ${store.drawerOpen ? 'open' : ''}">
        <div class="sidebar-profile">
          ${renderAvatar(renterName, renterPhoto)}
          <div class="sidebar-profile-meta">
            <div class="sidebar-profile-name">${esc(renterName)}</div>
            <div class="sidebar-profile-sub">${isActive ? `Room ${esc(linkedRenter?.roomNumber || linkInfo.roomNumber || '')}` : esc(store.user?.email || 'Renter')}</div>
          </div>
        </div>

        <div class="sidebar-section-label">${esc(bi('Navigation', 'नेविगेशन', lang))}</div>
        <nav class="nav-list">
          ${navTabs.map((n) => `
            <button class="nav-item ${tab === n.id ? 'active' : ''}" data-action="nav-renter" data-tab="${n.id}">
              <span class="material-symbols-rounded">${n.icon}</span>
              <span class="nav-label">${esc(n.label)} ${unseenDot(n.dot, true)}</span>
              ${countBadge(n.badge, n.badgeVar)}
            </button>
          `).join('')}
        </nav>

        <div class="sidebar-section-label">${esc(bi('Tenant Menu', 'किरायेदार मेन्यू', lang))}</div>
        <div class="nav-list">
          ${isActive ? `
            <button class="nav-item" data-action="open-modal" data-modal="renter-kyc">
              <span class="material-symbols-rounded">badge</span>
              <span class="nav-label">${esc(bi('My KYC Profile', 'मेरी KYC प्रोफ़ाइल', lang))}</span>
            </button>
            <button class="nav-item" data-action="open-modal" data-modal="renter-agreement">
              <span class="material-symbols-rounded">description</span>
              <span class="nav-label">${esc(bi('Rent Agreement', 'रेंट एग्रीमेंट', lang))} ${unseenDot(unseen.hasUnseenAgreement, true)}</span>
            </button>
            <button class="nav-item ${tab === 'COMMS' && store.renterCommsSubTab === 0 ? 'active' : ''}" data-action="open-renter-comms" data-subtab="0">
              <span class="material-symbols-rounded">campaign</span>
              <span class="nav-label">${esc(bi('Notices', 'सूचनाएं', lang))} ${unseenDot(unseen.hasUnseenNotices, true)}</span>
              ${countBadge(notices.length, 'blue')}
            </button>
            <button class="nav-item ${tab === 'COMMS' && store.renterCommsSubTab === 1 ? 'active' : ''}" data-action="open-renter-comms" data-subtab="1">
              <span class="material-symbols-rounded">build</span>
              <span class="nav-label">${esc(bi('My Issues', 'मेरी शिकायतें', lang))} ${unseenDot(unseen.hasUnseenIssues, true)}</span>
              ${countBadge(openIssues)}
            </button>
            <button class="nav-item danger" data-action="unlink-property">
              <span class="material-symbols-rounded">link_off</span>
              <span class="nav-label">${esc(bi('Unlink Property', 'प्रॉपर्टी अनलिंक करें', lang))}</span>
            </button>
          ` : ''}
          <button class="nav-item ${tab === 'NEARBY' ? 'active' : ''}" data-action="nav-renter" data-tab="NEARBY">
            <span class="material-symbols-rounded">location_on</span>
            <span class="nav-label">${esc(bi('Nearby Vacant Rooms', 'आसपास के खाली कमरे', lang))}</span>
          </button>
        </div>

        ${renderThemeBar(store.themeMode, lang)}

        <div class="nav-list" style="margin-top:auto;padding-bottom:16px;">
          <button class="nav-item danger" data-action="sign-out">
            <span class="material-symbols-rounded">logout</span>
            <span class="nav-label">${esc(t('signOut', lang))}</span>
          </button>
        </div>
      </aside>

      <div class="main-area">
        <header class="topbar">
          <div class="topbar-left">
            <button class="menu-btn" data-action="toggle-drawer" aria-label="Menu">
              <span class="material-symbols-rounded">menu</span>
            </button>
            <div>
              <div class="topbar-title">${esc(t('appName', lang))}</div>
              <div class="topbar-sub">${esc(renterName)} • ${esc(bi('Tenant Portal', 'किरायेदार पोर्टल', lang))}</div>
            </div>
          </div>
          <div class="topbar-actions">
            <button class="btn btn-secondary btn-sm" data-action="toggle-lang">
              <span class="material-symbols-rounded" style="font-size:17px;">translate</span> ${lang === 'EN' ? 'हिन्दी' : 'EN'}
            </button>
          </div>
        </header>
        <main class="page-container">${pageHtml}</main>
      </div>

      <nav class="bottom-nav">
        ${navTabs.map((n) => `
          <button class="bottom-nav-btn ${tab === n.id ? 'active' : ''}" data-action="nav-renter" data-tab="${n.id}">
            <span class="bottom-nav-icon-wrap">
              <span class="material-symbols-rounded">${n.icon}</span>
              ${n.badge > 0 ? countBadge(n.badge, n.badgeVar) : unseenDot(n.dot, true)}
            </span>
            <span>${esc(n.label)}</span>
          </button>
        `).join('')}
      </nav>
    </div>
  `;
}
