import { esc, initials } from '../utils/format.js';
import { t, bi } from '../utils/i18n.js';

export function unseenDot(show, small = false) {
  if (!show) return '';
  return `<span class="unseen-dot ${small ? 'sm' : ''}" title="New activity"></span>`;
}

export function countBadge(count, variant = '') {
  if (!count || count <= 0) return '';
  const text = count > 99 ? '99+' : String(count);
  return `<span class="count-badge ${variant}">${text}</span>`;
}

export function statusPill(label, variant = 'muted') {
  return `<span class="pill pill-${variant}">${esc(label)}</span>`;
}

export function emptyState({ icon = 'inbox', title, subtitle = '', actionHtml = '' }) {
  return `
    <div class="empty-state">
      <span class="material-symbols-rounded">${esc(icon)}</span>
      <h3>${esc(title)}</h3>
      ${subtitle ? `<p>${esc(subtitle)}</p>` : ''}
      ${actionHtml}
    </div>
  `;
}

export function renderAuthScreen(lang) {
  return `
    <div class="auth-shell">
      <div class="auth-card">
        <div class="auth-logo"><span class="material-symbols-rounded">apartment</span></div>
        <h1>${esc(t('appName', lang))}</h1>
        <p class="auth-subtitle">
          ${esc(bi(
            'Manage rooms, rent bills, meter readings, agreements, and tenant requests — synced live with your Android app.',
            'कमरे, किराया बिल, मीटर रीडिंग, एग्रीमेंट और शिकायतें मैनेज करें — Android ऐप के साथ लाइव सिंक।',
            lang
          ))}
        </p>
        <button class="btn btn-google" data-action="google-signin">
          <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true">
            <path fill="#FFC107" d="M43.6 20.1H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 8 3l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.7-.4-3.9z"/>
            <path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 8 3l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z"/>
            <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z"/>
            <path fill="#1976D2" d="M43.6 20.1H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.7-.4-3.9z"/>
          </svg>
          <span>${esc(bi('Continue with Google', 'Google से साइन इन करें', lang))}</span>
        </button>
        <p style="margin-top:16px;font-size:12px;color:var(--text-muted);">
          ${esc(bi('Same Google account & cloud data as your Android app', 'वही Google अकाउंट और क्लाउड डेटा जो आपके Android ऐप में है', lang))}
        </p>
      </div>
    </div>
  `;
}

export function renderRolePicker(user, lang) {
  return `
    <div class="auth-shell">
      <div class="auth-card">
        <div class="auth-logo"><span class="material-symbols-rounded">badge</span></div>
        <h1>${esc(bi('Choose Your Role', 'अपनी भूमिका चुनें', lang))}</h1>
        <p class="auth-subtitle">${esc(user.email || user.displayName || '')}</p>
        <div class="role-grid">
          <button class="role-card" data-action="choose-role" data-role="OWNER">
            <span class="material-symbols-rounded">domain</span>
            <h3>${esc(bi('Property Owner', 'मकान मालिक'))}</h3>
            <p>${esc(bi('Manage rooms, tenants, bills, approvals & P&L', 'कमरे, किरायेदार, बिल और हिसाब मैनेज करें'))}</p>
          </button>
          <button class="role-card" data-action="choose-role" data-role="RENTER">
            <span class="material-symbols-rounded">person_pin_circle</span>
            <h3>${esc(bi('Tenant / Renter', 'किरायेदार'))}</h3>
            <p>${esc(bi('Join via code, submit meter, pay rent & view bills', 'कोड से जुड़ें, मीटर भेजें और बिल देखें'))}</p>
          </button>
        </div>
        <button class="btn btn-secondary" style="width:100%;" data-action="sign-out">
          <span class="material-symbols-rounded">logout</span> ${esc(t('signOut', lang))}
        </button>
      </div>
    </div>
  `;
}

export function renderThemeBar(themeMode, lang) {
  const modes = [
    { id: 'LIGHT', label: t('light', lang) },
    { id: 'DARK', label: t('dark', lang) },
    { id: 'SYSTEM', label: t('system', lang) }
  ];
  return `
    <div class="drawer-theme-bar">
      <span class="drawer-theme-bar-title">
        <span class="material-symbols-rounded" style="font-size:17px;">palette</span>
        ${esc(t('theme', lang))}
      </span>
      <div class="theme-seg-group">
        ${modes.map((m) => `
          <button class="theme-seg-btn ${themeMode === m.id ? 'active' : ''}" data-action="set-theme" data-theme-mode="${m.id}">
            ${esc(m.label)}
          </button>
        `).join('')}
      </div>
    </div>
  `;
}

export function renderAvatar(name, photoUrl) {
  if (photoUrl && (photoUrl.startsWith('http') || photoUrl.startsWith('data:image'))) {
    return `<div class="avatar"><img src="${esc(photoUrl)}" alt="${esc(name)}" /></div>`;
  }
  return `<div class="avatar">${esc(initials(name))}</div>`;
}
