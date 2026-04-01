import { api } from '../utils/api.js';
import { formatCurrency, formatDate, formatTime } from '../utils/format.js';

export function renderTransactions() {
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Transactions</h1>
        <p class="page-subtitle">All your imported transactions</p>
      </div>
    </div>

    <div class="transactions-header">
      <div class="filter-group">
        <select class="form-select" id="filter-account" style="min-width:180px;">
          <option value="">All Accounts</option>
        </select>
        <select class="form-select" id="filter-category" style="min-width:160px;">
          <option value="">All Categories</option>
        </select>
      </div>
    </div>

    <div class="table-container" id="transactions-table">
      <div class="loading-overlay"><div class="spinner"></div><span>Loading transactions...</span></div>
    </div>
  `;

  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'transactions') return;
    document.removeEventListener('page:mounted', handler);

    // Load accounts and categories for filters
    try {
      const [accounts, categories] = await Promise.all([
        api.getAccounts(),
        api.getCategories(),
      ]);

      const accSelect = document.getElementById('filter-account');
      if (accSelect && accounts.length > 0) {
        accSelect.innerHTML = '<option value="">All Accounts</option>' +
          accounts.map(a => `<option value="${a.id}">${a.nickname}</option>`).join('');
      }

      const catSelect = document.getElementById('filter-category');
      if (catSelect && categories.length > 0) {
        catSelect.innerHTML = '<option value="">All Categories</option>' +
          categories.map(c => `<option value="${c.name}">${c.icon || ''} ${c.name}</option>`).join('');
      }

      // Store accounts for color lookup
      window._accounts = accounts;

      await loadTransactions();

      accSelect?.addEventListener('change', loadTransactions);
      catSelect?.addEventListener('change', loadTransactions);
    } catch (err) {
      console.error(err);
    }
  }, { once: false });

  return html;
}

async function loadTransactions() {
  const container = document.getElementById('transactions-table');
  if (!container) return;

  const params = {};
  const accountId = document.getElementById('filter-account')?.value;
  const category = document.getElementById('filter-category')?.value;
  if (accountId) params.accountId = accountId;
  if (category) params.category = category;

  try {
    const transactions = await api.getTransactions(params);
    const accounts = window._accounts || [];

    if (transactions.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="icon">📋</div>
          <h3>No transactions found</h3>
          <p>Upload a bank statement to see transactions here.</p>
        </div>`;
      return;
    }

    container.innerHTML = `
      <table class="data-table">
        <thead>
          <tr>
            <th style="width:40px"></th>
            <th>Date</th>
            <th>Description</th>
            <th>Category</th>
            <th style="text-align:right">Amount</th>
            <th>Type</th>
          </tr>
        </thead>
        <tbody>
          ${transactions.map(t => {
            const acctColor = getColor(t.accountId, accounts);
            const isDebit = t.transactionType === 'DEBIT';
            return `
              <tr>
                <td><span class="account-dot" style="background:${acctColor}"></span></td>
                <td style="white-space:nowrap">
                  ${formatDate(t.transactionDate)}
                  ${t.transactionTime ? `<span class="text-muted" style="font-size:0.75rem;margin-left:4px;">${formatTime(t.transactionTime)}</span>` : ''}
                </td>
                <td>${t.description}${t.duplicateOfId ? ' <span class="badge badge-status error" style="font-size:0.6rem;">DUP</span>' : ''}</td>
                <td><span class="badge" style="background:rgba(139,146,165,0.15);color:var(--text-secondary);">${t.category || '—'}</span></td>
                <td class="amount ${isDebit ? 'amount-debit' : 'amount-credit'}" style="text-align:right">
                  ${isDebit ? '-' : '+'}${formatCurrency(t.amount)}
                </td>
                <td><span class="badge badge-status ${isDebit ? 'error' : 'done'}">${t.transactionType}</span></td>
              </tr>`;
          }).join('')}
        </tbody>
      </table>`;
  } catch (err) {
    container.innerHTML = `<div class="empty-state"><h3>Error loading transactions</h3><p>${err.message}</p></div>`;
  }
}

function getColor(accountId, accounts) {
  const a = accounts.find(a => a.id === accountId);
  return a ? a.color : '#6b7280';
}
