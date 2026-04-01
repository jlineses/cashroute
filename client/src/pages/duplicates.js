import { api } from '../utils/api.js';
import { formatCurrency, formatDate } from '../utils/format.js';

export function renderDuplicates() {
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Review Duplicates</h1>
        <p class="page-subtitle">Transactions flagged as potential duplicates</p>
      </div>
    </div>
    
    <div id="duplicates-container">
      <div class="loading-overlay"><div class="spinner"></div><span>Loading duplicates...</span></div>
    </div>
  `;

  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'duplicates') return;
    document.removeEventListener('page:mounted', handler);
    
    await loadDuplicates();
  }, { once: false });

  return html;
}

async function loadDuplicates() {
  const container = document.getElementById('duplicates-container');
  if (!container) return;

  try {
    const duplicates = await api.getDuplicates();
    
    if (duplicates.length === 0) {
      container.innerHTML = `
        <div class="empty-state">
          <div class="icon">✅</div>
          <h3>All caught up</h3>
          <p>No pending duplicates to review.</p>
        </div>`;
      return;
    }

    container.innerHTML = `
      <div class="card">
        <table class="data-table">
          <thead>
            <tr>
              <th>Date</th>
              <th>Description</th>
              <th style="text-align:right">Amount</th>
              <th>Type</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            ${duplicates.map(t => {
              const isDebit = t.transactionType === 'DEBIT';
              return `
                <tr id="dup-row-${t.id}">
                  <td>${formatDate(t.transactionDate)}</td>
                  <td>${t.description}</td>
                  <td class="amount ${isDebit ? 'amount-debit' : 'amount-credit'}" style="text-align:right">
                    ${isDebit ? '-' : '+'}${formatCurrency(t.amount)}
                  </td>
                  <td><span class="badge badge-status ${isDebit ? 'error' : 'done'}">${t.transactionType}</span></td>
                  <td>
                    <div style="display:flex; gap:8px;">
                      <button class="btn btn-secondary btn-sm" data-keep="${t.id}">Keep Both</button>
                      <button class="btn btn-danger btn-sm" data-discard="${t.id}">Discard</button>
                    </div>
                  </td>
                </tr>`;
            }).join('')}
          </tbody>
        </table>
      </div>
    `;

    // Bind actions
    container.querySelectorAll('[data-keep]').forEach(btn => {
      btn.addEventListener('click', () => resolveDuplicate(btn.dataset.keep, 'keep'));
    });
    container.querySelectorAll('[data-discard]').forEach(btn => {
      btn.addEventListener('click', () => resolveDuplicate(btn.dataset.discard, 'discard'));
    });

  } catch (err) {
    container.innerHTML = `<div class="empty-state"><h3>Error loading duplicates</h3><p>${err.message}</p></div>`;
  }
}

async function resolveDuplicate(id, action) {
  try {
    const row = document.getElementById(`dup-row-${id}`);
    if (row) row.style.opacity = '0.5';
    
    await api.resolveDuplicate(id, action);
    window.showToast(`Duplicate resolved (${action})`, 'success');
    await loadDuplicates();
  } catch (err) {
    window.showToast('Failed to resolve duplicate: ' + err.message, 'error');
    const row = document.getElementById(`dup-row-${id}`);
    if (row) row.style.opacity = '1';
  }
}
