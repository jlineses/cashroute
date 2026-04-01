import { api } from '../utils/api.js';
import { formatCurrency, formatDate } from '../utils/format.js';

export function renderTransfers() {
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Review Transfers</h1>
        <p class="page-subtitle">Suggested money transfers between your accounts</p>
      </div>
    </div>
    
    <div id="transfers-container">
      <div class="loading-overlay"><div class="spinner"></div><span>Loading transfer suggestions...</span></div>
    </div>
  `;

  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'transfers') return;
    document.removeEventListener('page:mounted', handler);
    
    await loadTransfers();
  }, { once: false });

  return html;
}

async function loadTransfers() {
  const container = document.getElementById('transfers-container');
  if (!container) return;

  try {
    const transfers = await api.getSuggestedTransfers();
    // Fetch accounts to get names/colors
    const accounts = await api.getAccounts();
    const acctMap = new Map(accounts.map(a => [a.id, a]));
    
    if (transfers.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="icon">💸</div>
          <h3>All caught up</h3>
          <p>No pending transfers to review.</p>
        </div>`;
      return;
    }

    container.innerHTML = transfers.map(link => {
      const debitTx = link.debitTransaction;
      const creditTx = link.creditTransaction;
      
      const debitAcct = acctMap.get(debitTx.accountId);
      const creditAcct = acctMap.get(creditTx.accountId);

      return `
        <div class="card" style="margin-bottom: 20px;" id="transfer-card-${link.transferLinkId}">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px;">
            <div style="font-size: 0.85rem; color: var(--text-secondary);">
              Suggested Transfer • Match Score: <span class="text-accent">${link.matchScore}</span>
            </div>
            <div style="display: flex; gap: 8px;">
              <button class="btn btn-secondary btn-sm" data-action="REJECT" data-id="${link.transferLinkId}">Reject & Keep Separate</button>
              <button class="btn btn-primary btn-sm" data-action="CONFIRM" data-id="${link.transferLinkId}">Confirm Transfer</button>
            </div>
          </div>
          
          <div style="display: grid; grid-template-columns: 1fr 40px 1fr; gap: 16px; align-items: center;">
            <!-- DEBIT SIDE (From) -->
            <div style="padding: 16px; background: var(--bg-card-hover); border-radius: var(--radius-sm); border-left: 4px solid var(--accent-red);">
              <div style="font-size: 0.75rem; text-transform: uppercase; color: var(--text-muted); margin-bottom: 8px;">Outflow from</div>
              <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 12px;">
                <span class="account-dot" style="background:${debitAcct?.color || '#ccc'}"></span>
                <span style="font-weight: 500;">${debitAcct?.nickname || 'Unknown'}</span>
              </div>
              <div style="display: flex; justify-content: space-between; align-items: baseline;">
                <div style="color: var(--text-secondary); font-size: 0.9rem;">${formatDate(debitTx.transactionDate)}</div>
                <div class="amount amount-debit" style="font-size: 1.1rem;">-${formatCurrency(debitTx.amount)}</div>
              </div>
              <div style="color: var(--text-muted); font-size: 0.85rem; margin-top: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                "${debitTx.description}"
              </div>
            </div>

            <!-- ARROW -->
            <div style="text-align: center; color: var(--text-muted); font-size: 1.5rem;">
              →
            </div>

            <!-- CREDIT SIDE (To) -->
            <div style="padding: 16px; background: var(--bg-card-hover); border-radius: var(--radius-sm); border-left: 4px solid var(--accent-green);">
              <div style="font-size: 0.75rem; text-transform: uppercase; color: var(--text-muted); margin-bottom: 8px;">Inflow to</div>
              <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 12px;">
                <span class="account-dot" style="background:${creditAcct?.color || '#ccc'}"></span>
                <span style="font-weight: 500;">${creditAcct?.nickname || 'Unknown'}</span>
              </div>
              <div style="display: flex; justify-content: space-between; align-items: baseline;">
                <div style="color: var(--text-secondary); font-size: 0.9rem;">${formatDate(creditTx.transactionDate)}</div>
                <div class="amount amount-credit" style="font-size: 1.1rem;">+${formatCurrency(creditTx.amount)}</div>
              </div>
              <div style="color: var(--text-muted); font-size: 0.85rem; margin-top: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
                "${creditTx.description}"
              </div>
            </div>
          </div>
        </div>
      `;
    }).join('');

    // Bind actions
    container.querySelectorAll('button[data-action]').forEach(btn => {
      btn.addEventListener('click', () => resolveTransfer(btn.dataset.id, btn.dataset.action));
    });

  } catch (err) {
    container.innerHTML = `<div class="empty-state"><h3>Error loading transfers</h3><p>${err.message}</p></div>`;
  }
}

async function resolveTransfer(id, action) {
  try {
    const card = document.getElementById(`transfer-card-${id}`);
    if (card) card.style.opacity = '0.5';
    
    await api.resolveTransfer(id, action);
    window.showToast(`Transfer suggestion resolved (${action})`, 'success');
    await loadTransfers();
  } catch (err) {
    window.showToast('Failed to resolve transfer: ' + err.message, 'error');
    const card = document.getElementById(`transfer-card-${id}`);
    if (card) card.style.opacity = '1';
  }
}
