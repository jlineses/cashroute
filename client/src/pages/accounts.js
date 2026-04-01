import { api } from '../utils/api.js';
import { accountTypeLabel } from '../utils/format.js';

export function renderAccounts() {
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Accounts</h1>
        <p class="page-subtitle">Manage your bank accounts and e-wallets</p>
      </div>
      <button class="btn btn-primary" id="btn-add-account">
        <span>+</span> Add Account
      </button>
    </div>
    <div class="accounts-grid" id="accounts-list">
      <div class="loading-overlay"><div class="spinner"></div><span>Loading accounts...</span></div>
    </div>
    <div id="account-modal-root"></div>
  `;

  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'accounts') return;
    document.removeEventListener('page:mounted', handler);

    await loadAccounts();

    document.getElementById('btn-add-account')?.addEventListener('click', () => showModal());
  }, { once: false });

  return html;
}

async function loadAccounts() {
  try {
    const accounts = await api.getAccounts();
    const container = document.getElementById('accounts-list');
    if (!container) return;

    if (accounts.length === 0) {
      container.innerHTML = `
        <div class="empty-state" style="grid-column: 1 / -1">
          <div class="icon">🏦</div>
          <h3>No accounts yet</h3>
          <p>Add your bank accounts, credit cards, and e-wallets to start tracking your finances.</p>
          <button class="btn btn-primary" style="margin-top:16px" onclick="document.getElementById('btn-add-account').click()">
            Add Your First Account
          </button>
        </div>`;
      return;
    }

    container.innerHTML = accounts.map(a => `
      <div class="account-card" style="--account-color: ${a.color}">
        <div class="bank-name">${a.bankName}</div>
        <div class="nickname">${a.nickname}</div>
        <div class="account-meta">
          <span>💳 ${accountTypeLabel(a.accountType)}</span>
          ${a.lastFourDigits ? `<span>•••• ${a.lastFourDigits}</span>` : ''}
        </div>
        <div class="card-actions">
          <button class="btn btn-secondary btn-sm" data-edit="${a.id}">Edit</button>
          <button class="btn btn-danger btn-sm" data-delete="${a.id}">Delete</button>
        </div>
      </div>
    `).join('');

    // Attach event listeners
    container.querySelectorAll('[data-delete]').forEach(btn => {
      btn.addEventListener('click', async () => {
        if (confirm('Delete this account and all its transactions?')) {
          await api.deleteAccount(btn.dataset.delete);
          window.showToast('Account deleted', 'success');
          await loadAccounts();
        }
      });
    });

    container.querySelectorAll('[data-edit]').forEach(btn => {
      btn.addEventListener('click', () => {
        const acct = accounts.find(a => a.id === parseInt(btn.dataset.edit));
        if (acct) showModal(acct);
      });
    });
  } catch (err) {
    window.showToast('Failed to load accounts: ' + err.message, 'error');
  }
}

function showModal(existing = null) {
  const root = document.getElementById('account-modal-root');
  if (!root) return;

  root.innerHTML = `
    <div class="modal-overlay" id="modal-overlay">
      <div class="modal">
        <h2 class="modal-title">${existing ? 'Edit Account' : 'Add New Account'}</h2>
        <form id="account-form">
          <div class="form-group">
            <label class="form-label" for="bank-name">Bank Name</label>
            <input class="form-input" id="bank-name" required placeholder="e.g., BDO, BPI, GCash" value="${existing?.bankName || ''}" />
          </div>
          <div class="form-group">
            <label class="form-label" for="account-type">Account Type</label>
            <select class="form-select" id="account-type" required>
              <option value="SAVINGS" ${existing?.accountType === 'SAVINGS' ? 'selected' : ''}>Savings</option>
              <option value="CHECKING" ${existing?.accountType === 'CHECKING' ? 'selected' : ''}>Checking</option>
              <option value="CREDIT_CARD" ${existing?.accountType === 'CREDIT_CARD' ? 'selected' : ''}>Credit Card</option>
              <option value="E_WALLET" ${existing?.accountType === 'E_WALLET' ? 'selected' : ''}>E-Wallet</option>
              <option value="LOAN" ${existing?.accountType === 'LOAN' ? 'selected' : ''}>Loan</option>
            </select>
          </div>
          <div class="form-group">
            <label class="form-label" for="nickname">Nickname</label>
            <input class="form-input" id="nickname" required placeholder="e.g., BDO Savings" value="${existing?.nickname || ''}" />
          </div>
          <div class="form-group">
            <label class="form-label" for="last-four">Last 4 Digits (optional)</label>
            <input class="form-input" id="last-four" maxlength="4" placeholder="1234" value="${existing?.lastFourDigits || ''}" />
          </div>
          <div class="form-group">
            <label class="form-label" for="color">Color</label>
            <input type="color" id="color" class="form-input" style="height:40px;padding:4px;" value="${existing?.color || '#00d4aa'}" />
          </div>
          <div class="modal-actions">
            <button type="button" class="btn btn-secondary" id="cancel-modal">Cancel</button>
            <button type="submit" class="btn btn-primary">${existing ? 'Save Changes' : 'Create Account'}</button>
          </div>
        </form>
      </div>
    </div>
  `;

  document.getElementById('cancel-modal').addEventListener('click', () => root.innerHTML = '');
  document.getElementById('modal-overlay').addEventListener('click', (e) => {
    if (e.target === e.currentTarget) root.innerHTML = '';
  });

  document.getElementById('account-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const data = {
      bankName: document.getElementById('bank-name').value,
      accountType: document.getElementById('account-type').value,
      nickname: document.getElementById('nickname').value,
      lastFourDigits: document.getElementById('last-four').value || null,
      color: document.getElementById('color').value,
    };

    try {
      if (existing) {
        await api.updateAccount(existing.id, data);
        window.showToast('Account updated', 'success');
      } else {
        await api.createAccount(data);
        window.showToast('Account created', 'success');
      }
      root.innerHTML = '';
      await loadAccounts();
    } catch (err) {
      window.showToast('Error: ' + err.message, 'error');
    }
  });
}
