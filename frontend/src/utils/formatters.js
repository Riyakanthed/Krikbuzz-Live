export function badgeClasses(badge) {
  switch (badge) {
    case 'W':
      return 'bg-rose-500 text-white border-rose-400/60 shadow-sm shadow-rose-900/40';
    case '6':
      return 'bg-amber-400 text-slate-950 border-amber-300 shadow-sm shadow-amber-900/40 font-extrabold';
    case '4':
      return 'bg-emerald-500 text-slate-950 border-emerald-400 shadow-sm shadow-emerald-900/40 font-bold';
    case 'WD':
    case 'NB':
    case 'LB':
    case 'B':
      return 'bg-sky-500/20 text-sky-300 border-sky-400/40';
    case '0':
      return 'bg-slate-800 text-slate-400 border-slate-700';
    default:
      return 'bg-slate-700/80 text-slate-100 border-slate-600';
  }
}

export function formatTime(iso) {
  if (!iso) return '';
  try {
    return new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  } catch {
    return '';
  }
}

export function shortTeam(name) {
  if (!name) return '';
  const map = {
    India: 'IND',
    Australia: 'AUS',
    'Mumbai Indians': 'MI',
    'Chennai Super Kings': 'CSK',
  };
  return map[name] || name.slice(0, 3).toUpperCase();
}
