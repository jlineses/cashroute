export function renderNavbar(activePage, onNavigate) {
  const pages = [
    { id: 'dashboard', icon: '📊', label: 'Dashboard' },
    { id: 'accounts', icon: '🏦', label: 'Accounts' },
    { id: 'upload', icon: '📤', label: 'Upload' },
    { id: 'transactions', icon: '📋', label: 'Transactions' },
    { id: 'duplicates', icon: '👯', label: 'Review Duplicates' },
    { id: 'transfers', icon: '💸', label: 'Review Transfers' },
    { id: 'settings', icon: '⚙️', label: 'Settings' },
  ];

  return `
    <div class="nav-brand">
      <h1>FinancialTrap</h1>
      <div class="subtitle">Personal Finance Dashboard</div>
    </div>
    <div class="nav-links">
      ${pages.map(p => `
        <button class="nav-link ${activePage === p.id ? 'active' : ''}" data-page="${p.id}" id="nav-${p.id}">
          <span class="icon">${p.icon}</span>
          <span>${p.label}</span>
        </button>
      `).join('')}
    </div>
    <div style="padding: 16px 20px; border-top: 1px solid var(--glass-border);">
      <div style="font-size: 0.7rem; color: var(--text-muted);">v0.1.0 • Self-Hosted</div>
    </div>
  `;
}
