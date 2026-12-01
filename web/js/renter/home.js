import { esc, fmtMoney, fmtDateTime } from '../utils/format.js';
import { bi } from '../utils/i18n.js';
import { unseenDot, countBadge, statusPill, emptyState } from '../components/ui.js';

export function renderRenterHome(store, unseen) {
  const lang = store.language;
  const { linkInfo, activeJoinRequest, ownerProfile, linkedRenter, agreement, notices, issues, vacateRequests } = store.renter;

  // Unlinked Renter View -> Join by Property Code or Browse Nearby Vacant Rooms
  if (!linkInfo || linkInfo.status !== 'ACTIVE') {
    return `
      <div class="kpi-hero">
        <div class="kpi-hero-label">${esc(bi('Tenant Portal', 'किरायेदार पोर्टल', lang))}</div>
        <div class="kpi-hero-amount" style="font-size:26px;">${esc(bi('Connect to Your Property', 'अपनी प्रॉपर्टी से जुड़ें', lang))}</div>
        <p style="margin-top:8px;opacity:0.9;font-size:14px;">
          ${esc(bi('Enter your landlord’s 8-character Property Code to access bills, meter submissions, notices, and rent agreements.', 'अपने मकान मालिक का 8-अक्षर वाला प्रॉपर्टी कोड डालें।', lang))}
        </p>
      </div>

      ${activeJoinRequest && activeJoinRequest.status === 'PENDING' ? `
        <div class="card" style="margin-bottom:16px;">
          <div class="entity-head">
            <div>
              <div class="entity-title">${esc(bi('Join Request Pending Approval', 'जॉइन अनुरोध पेंडिंग है', lang))}</div>
              <div class="entity-sub">Code: <strong>${esc(activeJoinRequest.propertyCode || '—')}</strong> • Requested Room: ${esc(activeJoinRequest.requestedRoom || 'Any')} • ${esc(fmtDateTime(activeJoinRequest.createdAt))}</div>
            </div>
            ${statusPill('PENDING', 'amber')}
          </div>
          <div style="margin-top:12px;">
            <button class="btn btn-danger btn-sm" data-action="cancel-join-request">Cancel Join Request</button>
          </div>
        </div>
      ` : `
        <div class="card" style="margin-bottom:16px;">
          <h3 style="margin-bottom:10px;">${esc(bi('Join via Property Code', 'प्रॉपर्टी कोड से जुड़ें', lang))}</h3>
          <form id="form-lookup-code" style="display:flex;gap:10px;flex-wrap:wrap;">
            <input name="propertyCode" required placeholder="e.g. 4829-XKMP" style="flex:1;min-width:200px;border:1px solid var(--border);background:var(--input-bg);color:var(--text-primary);border-radius:10px;padding:10px 12px;font-size:15px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;" />
            <button class="btn btn-primary" type="submit"><span class="material-symbols-rounded">search</span> ${esc(bi('Find Property', 'प्रॉपर्टी खोजें', lang))}</button>
          </form>
        </div>
      `}

      <div class="quick-row">
        <button class="quick-card" data-action="nav-renter" data-tab="NEARBY">
          <div class="stat-icon-box blue"><span class="material-symbols-rounded">location_on</span></div>
          <div style="flex:1;">
            <div class="quick-card-title">${esc(bi('Find Nearby Vacant Rooms', 'आसपास के खाली कमरे खोजें', lang))}</div>
            <div class="quick-card-sub">${esc(bi('Browse public listings shared by property owners', 'मकान मालिकों की खाली रूम लिस्टिंग देखें', lang))}</div>
          </div>
          <span class="material-symbols-rounded">chevron_right</span>
        </button>
      </div>
    `;
  }

  const due = Number(linkedRenter?.currentDueBalance || 0);
  const openIssues = issues.filter((i) => i.status !== 'RESOLVED').length;
  const activeVacate = vacateRequests.find((v) => v.status === 'PENDING');
  const ownerName = ownerProfile?.ownerName || linkInfo.ownerName || 'Property Owner';
  const ownerUpi = ownerProfile?.upiId || '';

  return `
    <div class="kpi-hero">
      <div class="kpi-hero-top">
        <div>
          <div class="kpi-hero-label">${due > 0 ? esc(bi('Current Rent Due', 'वर्तमान बकाया किराया', lang)) : esc(bi('All Caught Up', 'कोई बकाया नहीं', lang))}</div>
          <div class="kpi-hero-amount">${esc(fmtMoney(Math.max(0, due)))}</div>
        </div>
        <div style="text-align:right;">
          <div class="kpi-hero-label">Room ${esc(linkedRenter?.roomNumber || linkInfo.roomNumber || '—')}</div>
          <div style="font-size:15px;font-weight:700;margin-top:4px;">${esc(ownerName)}</div>
        </div>
      </div>
      <div class="kpi-hero-meta" style="align-items:center;justify-content:space-between;">
        <div style="display:flex;gap:20px;flex-wrap:wrap;">
          <div>
            <div class="kpi-mini-label">${esc(bi('Monthly Rent', 'मासिक किराया', lang))}</div>
            <div class="kpi-mini-val">${esc(fmtMoney(linkedRenter?.monthlyRent || 0))}</div>
          </div>
          <div>
            <div class="kpi-mini-label">${esc(bi('Security Deposit', 'सिक्योरिटी जमा', lang))}</div>
            <div class="kpi-mini-val">${esc(fmtMoney(linkedRenter?.securityPaid || 0))}</div>
          </div>
          <div>
            <div class="kpi-mini-label">${esc(bi('Elec. Rate', 'बिजली दर', lang))}</div>
            <div class="kpi-mini-val">₹${Number(linkedRenter?.electricityUnitRate || 10)}/u</div>
          </div>
        </div>
        <button class="btn" style="background:#fff;color:#047857;" data-action="open-modal" data-modal="renter-pay">
          <span class="material-symbols-rounded">payments</span> ${esc(bi('Pay Now', 'अभी भुगतान करें', lang))}
        </button>
      </div>
    </div>

    ${activeVacate ? `
      <div class="info-banner amber" style="margin-bottom:16px;justify-content:space-between;align-items:center;">
        <div>
          <strong>Vacate Notice Pending:</strong> Requested move-out on <strong>${esc(activeVacate.requestedMoveOutDate)}</strong>. Waiting for owner approval.
        </div>
        <button class="btn btn-danger btn-sm" data-action="cancel-vacate" data-id="${esc(activeVacate.requestId)}">Cancel</button>
      </div>
    ` : ''}

    <!-- Quick Action Cards with Green Unseen Dots -->
    <div class="quick-row">
      <button class="quick-card" data-action="open-modal" data-modal="renter-agreement">
        <div class="stat-icon-box green"><span class="material-symbols-rounded">description</span></div>
        <div style="flex:1;">
          <div class="quick-card-title">
            ${esc(bi('Rent Agreement', 'रेंट एग्रीमेंट', lang))}
            ${unseenDot(unseen.hasUnseenAgreement, true)}
          </div>
          <div class="quick-card-sub">
            ${agreement ? (agreement.renterAcknowledged ? 'Acknowledged ✓' : 'Tap to review & acknowledge') : 'Not uploaded yet'}
          </div>
        </div>
      </button>

      <button class="quick-card" data-action="open-renter-comms" data-subtab="0">
        <div class="stat-icon-box blue"><span class="material-symbols-rounded">campaign</span></div>
        <div style="flex:1;">
          <div class="quick-card-title">
            ${esc(bi('Notices', 'सूचनाएं', lang))}
            ${unseenDot(unseen.hasUnseenNotices, true)}
            ${countBadge(notices.length, 'blue')}
          </div>
          <div class="quick-card-sub">${esc(bi('Owner announcements & updates', 'मकान मालिक की सूचनाएं', lang))}</div>
        </div>
      </button>

      <button class="quick-card" data-action="open-renter-comms" data-subtab="1">
        <div class="stat-icon-box amber"><span class="material-symbols-rounded">build</span></div>
        <div style="flex:1;">
          <div class="quick-card-title">
            ${esc(bi('Raise Issue', 'शिकायत दर्ज करें', lang))}
            ${unseenDot(unseen.hasUnseenIssues, true)}
            ${countBadge(openIssues)}
          </div>
          <div class="quick-card-sub">${esc(bi(`${openIssues} open complaints`, `${openIssues} खुली शिकायतें`, lang))}</div>
        </div>
      </button>
    </div>

    <div class="card">
      <div class="entity-head">
        <div>
          <div class="entity-title">${esc(bi('Landlord & Room Details', 'मकान मालिक और कमरे की जानकारी', lang))}</div>
          <div class="entity-sub">
            Owner: <strong>${esc(ownerName)}</strong>
            ${ownerProfile?.ownerPhone ? ` • Phone: ${esc(ownerProfile.ownerPhone)}` : ''}
            ${ownerUpi ? ` • UPI: <code>${esc(ownerUpi)}</code>` : ''}
          </div>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button class="btn btn-secondary btn-sm" data-action="open-modal" data-modal="renter-kyc">
            <span class="material-symbols-rounded">badge</span> ${esc(bi('Edit KYC', 'KYC अपडेट', lang))}
          </button>
          ${!activeVacate ? `
            <button class="btn btn-danger btn-sm" data-action="open-modal" data-modal="renter-vacate">
              <span class="material-symbols-rounded">moving</span> ${esc(bi('Vacate Room', 'कमरा खाली करें', lang))}
            </button>
          ` : ''}
        </div>
      </div>
    </div>
  `;
}

export function renderNearbyRooms(store) {
  const lang = store.language;
  const list = store.nearbyResults || [];
  return `
    <div class="section-head">
      <div style="display:flex;align-items:center;gap:10px;">
        <button class="btn btn-secondary btn-sm" data-action="nav-renter" data-tab="HOME"><span class="material-symbols-rounded">arrow_back</span></button>
        <h2>${esc(bi('Nearby Vacant Rooms', 'आसपास के खाली कमरे', lang))}</h2>
      </div>
    </div>

    <form id="form-search-nearby" style="display:flex;gap:10px;margin-bottom:16px;flex-wrap:wrap;">
      <input name="city" value="${esc(store.nearbyCityQuery)}" placeholder="Search by city, pincode, or area (leave blank for all)..." style="flex:1;min-width:220px;border:1px solid var(--border);background:var(--surface-elevated);color:var(--text-primary);border-radius:12px;padding:10px 14px;font-size:14px;" />
      <button class="btn btn-primary" type="submit"><span class="material-symbols-rounded">search</span> Search</button>
    </form>

    ${list.length === 0 ? emptyState({
      icon: 'travel_explore',
      title: store.nearbySearched ? 'No public vacant listings matched' : 'Discover Available Rooms',
      subtitle: 'Click Search to load opt-in vacant room listings published by property owners.'
    }) : `<div class="list-grid">${list.map((p) => `
      <div class="entity-card">
        <div class="entity-head">
          <div>
            <div class="entity-title">${esc(p.propertyTitle || p.ownerName)}</div>
            <div class="entity-sub">${esc([p.addressLine, p.landmark, p.city, p.pincode].filter(Boolean).join(', ') || 'Location not specified')}</div>
          </div>
          ${statusPill(`${p.vacantRoomsCount} Vacant`, 'paid')}
        </div>
        <div class="entity-metrics">
          <div class="metric-cell"><label>Rent Range</label><strong>${esc(fmtMoney(p.minRent))} – ${esc(fmtMoney(p.maxRent))}</strong></div>
          <div class="metric-cell"><label>Elec. Rate</label><strong>₹${Number(p.electricityUnitRate || 0)}/u</strong></div>
          <div class="metric-cell"><label>Owner</label><strong>${esc(p.ownerName)}</strong></div>
        </div>
        ${p.vacantRoomsSummary ? `<p style="font-size:12.5px;color:var(--text-secondary);">${esc(p.vacantRoomsSummary)}</p>` : ''}
        ${p.allowPublicContact && p.contactPhone ? `
          <div class="entity-actions">
            <a class="btn btn-primary btn-sm" href="tel:${esc(p.contactPhone)}"><span class="material-symbols-rounded">call</span> ${esc(p.contactPhone)}</a>
          </div>
        ` : ''}
      </div>
    `).join('')}</div>`}
  `;
}
