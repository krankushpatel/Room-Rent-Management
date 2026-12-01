export function esc(val) {
  return String(val ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function fmtMoney(amount) {
  const num = Number(amount || 0);
  const abs = Math.abs(num);
  const formatted = abs.toLocaleString('en-IN', {
    minimumFractionDigits: abs % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2
  });
  return `${num < 0 ? '-' : ''}₹${formatted}`;
}

export function fmtDate(ms) {
  if (!ms) return '—';
  try {
    return new Date(Number(ms)).toLocaleDateString('en-IN', {
      day: '2-digit',
      month: 'short',
      year: 'numeric'
    });
  } catch {
    return '—';
  }
}

export function fmtDateTime(ms) {
  if (!ms) return '—';
  try {
    return new Date(Number(ms)).toLocaleString('en-IN', {
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit'
    });
  } catch {
    return '—';
  }
}

export function todayIsoDate() {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function currentMonthYear() {
  return new Date().toLocaleDateString('en-US', { month: 'long', year: 'numeric' });
}

export function initials(name) {
  const parts = String(name || 'U').trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'U';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[1][0]).toUpperCase();
}

/**
 * Generates a positive 32-bit integer ID compatible with Android Room Int and Firestore `is int` rules.
 */
export function nextIntId(existingItems = []) {
  const maxExisting = existingItems.reduce((acc, item) => {
    const id = Number(item?.id || 0);
    return Number.isInteger(id) && id > acc && id < 2000000000 ? id : acc;
  }, 0);
  if (maxExisting > 0) return maxExisting + 1;
  return Math.max(1, Math.floor((Date.now() % 1000000000) / 10));
}

export function randomDocId(prefix = 'id') {
  const rand = Math.random().toString(36).slice(2, 10);
  return `${prefix}_${Date.now()}_${rand}`;
}

export function cleanPropertyCode(raw) {
  return String(raw || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
}

export function isValidPropertyCode(clean) {
  return /^[0-9]{4}[A-Z]{4}$/.test(clean) || /^[A-Z0-9]{8}$/.test(clean);
}

export function formatPropertyCode(clean) {
  const c = cleanPropertyCode(clean);
  if (c.length === 8) return `${c.slice(0, 4)}-${c.slice(4)}`;
  return c;
}

export function generateFormattedPropertyCode() {
  const digits = '0123456789';
  const letters = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
  let part1 = '';
  let part2 = '';
  for (let i = 0; i < 4; i++) part1 += digits[Math.floor(Math.random() * digits.length)];
  for (let i = 0; i < 4; i++) part2 += letters[Math.floor(Math.random() * letters.length)];
  return `${part1}-${part2}`;
}

export function buildWhatsAppUrl(phone, message) {
  const digits = String(phone || '').replace(/\D/g, '');
  const full = digits.length === 10 ? `91${digits}` : digits;
  return `https://wa.me/${full}?text=${encodeURIComponent(message)}`;
}

export function buildUpiUri({ upiId, name, amount, note }) {
  const params = new URLSearchParams({
    pa: String(upiId || '').trim(),
    pn: String(name || 'Landlord').trim(),
    cu: 'INR'
  });
  if (Number(amount) > 0) params.set('am', Number(amount).toFixed(2));
  if (note) params.set('tn', note);
  return `upi://pay?${params.toString()}`;
}

export function downloadCsv(filename, headers, rows) {
  const escapeCell = (v) => {
    const s = String(v ?? '');
    if (/[",\n]/.test(s)) return `"${s.replace(/"/g, '""')}"`;
    return s;
  };
  const csv = [headers.map(escapeCell).join(','), ...rows.map((r) => r.map(escapeCell).join(','))].join('\n');
  const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function printReceipt({
  landlordName,
  renterName,
  roomNumber,
  billMonthYear,
  amountPaid,
  paymentMode,
  paymentDateFormatted,
  transactionRef,
  remarks
}) {
  const win = window.open('', '_blank', 'width=640,height=780');
  if (!win) return;
  win.document.write(`<!DOCTYPE html>
<html><head><title>Rent Receipt</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, sans-serif; padding: 32px; color: #111827; }
  .box { border: 2px solid #059669; border-radius: 16px; padding: 24px; max-width: 520px; margin: 0 auto; }
  .head { display:flex; justify-content:space-between; align-items:center; border-bottom:1px solid #E5E7EB; padding-bottom:14px; margin-bottom:18px; }
  .badge { background:#ECFDF5; color:#047857; padding:5px 12px; border-radius:999px; font-weight:700; font-size:12px; }
  .row { display:flex; justify-content:space-between; padding:8px 0; border-bottom:1px dashed #E5E7EB; font-size:14px; }
  .total { font-size:22px; font-weight:800; color:#047857; margin-top:16px; text-align:right; }
</style></head><body>
  <div class="box">
    <div class="head">
      <div><h2 style="margin:0;">Rent Payment Receipt</h2><small style="color:#6B7280;">${esc(landlordName || 'Property Owner')}</small></div>
      <span class="badge">PAID</span>
    </div>
    <div class="row"><span>Tenant</span><strong>${esc(renterName)}</strong></div>
    <div class="row"><span>Room</span><strong>${esc(roomNumber)}</strong></div>
    <div class="row"><span>Billing Month</span><strong>${esc(billMonthYear || 'Rent Payment')}</strong></div>
    <div class="row"><span>Payment Date</span><strong>${esc(paymentDateFormatted || fmtDate(Date.now()))}</strong></div>
    <div class="row"><span>Payment Mode</span><strong>${esc(paymentMode)}</strong></div>
    ${transactionRef ? `<div class="row"><span>Transaction Ref</span><strong>${esc(transactionRef)}</strong></div>` : ''}
    ${remarks ? `<div class="row"><span>Remarks</span><strong>${esc(remarks)}</strong></div>` : ''}
    <div class="total">${fmtMoney(amountPaid)}</div>
  </div>
  <script>window.onload = () => window.print();</script>
</body></html>`);
  win.document.close();
}

export async function compressImageToDataUrl(file, maxWidth = 900, quality = 0.72) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Failed to read image'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('Invalid image file'));
      img.onload = () => {
        const scale = Math.min(1, maxWidth / Math.max(img.width, img.height, 1));
        const canvas = document.createElement('canvas');
        canvas.width = Math.round(img.width * scale);
        canvas.height = Math.round(img.height * scale);
        const ctx = canvas.getContext('2d');
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
        resolve(canvas.toDataURL('image/jpeg', quality));
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}

export async function readFileAsBase64(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Failed to read file'));
    reader.onload = () => {
      const result = String(reader.result || '');
      const comma = result.indexOf(',');
      resolve(comma >= 0 ? result.slice(comma + 1) : result);
    };
    reader.readAsDataURL(file);
  });
}

export function openBase64Pdf(base64, fileName = 'agreement.pdf') {
  const bytes = Uint8Array.from(atob(base64), (c) => c.charCodeAt(0));
  const blob = new Blob([bytes], { type: 'application/pdf' });
  const url = URL.createObjectURL(blob);
  window.open(url, '_blank');
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}
