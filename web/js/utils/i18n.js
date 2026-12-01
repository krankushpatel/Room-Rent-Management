const DICT = {
  appName: { EN: 'Rent Manager', HI: 'रेंट मैनेजर' },
  dashboard: { EN: 'Dashboard', HI: 'डैशबोर्ड' },
  renters: { EN: 'Renters', HI: 'किरायेदार' },
  bills: { EN: 'Bills', HI: 'बिल' },
  approve: { EN: 'Approve', HI: 'अप्रूव' },
  reports: { EN: 'Reports', HI: 'रिपोर्ट्स' },
  home: { EN: 'Home', HI: 'होम' },
  meter: { EN: 'Meter', HI: 'मीटर' },
  totalRooms: { EN: 'Total Rooms', HI: 'कुल कमरे' },
  occupiedRooms: { EN: 'Occupied Rooms', HI: 'भरे हुए कमरे' },
  vacantRooms: { EN: 'Vacant Rooms', HI: 'खाली कमरे' },
  dueRent: { EN: 'Due Rent', HI: 'बकाया किराया' },
  tenantIssues: { EN: 'Tenant Issues', HI: 'किरायेदार शिकायतें' },
  noticeBoard: { EN: 'Notice Board', HI: 'सूचना बोर्ड' },
  issuesNotices: { EN: 'Issues & Notices', HI: 'शिकायतें और सूचनाएं' },
  profileUpi: { EN: 'Profile & UPI', HI: 'प्रोफ़ाइल और UPI' },
  propertyInfo: { EN: 'Property Info', HI: 'प्रॉपर्टी जानकारी' },
  rentersData: { EN: 'Renters Data', HI: 'किरायेदार डेटा' },
  settings: { EN: 'Settings', HI: 'सेटिंग्स' },
  signOut: { EN: 'Sign Out', HI: 'साइन आउट' },
  theme: { EN: 'Theme', HI: 'थीम' },
  light: { EN: 'Light', HI: 'लाइट' },
  dark: { EN: 'Dark', HI: 'डार्क' },
  system: { EN: 'Auto', HI: 'ऑटो' }
};

export function t(key, lang = 'EN', fallback = '') {
  const entry = DICT[key];
  if (!entry) return fallback || key;
  return entry[lang] || entry.EN || fallback || key;
}

export function bi(en, hi, lang = 'EN') {
  return lang === 'HI' ? hi : en;
}
