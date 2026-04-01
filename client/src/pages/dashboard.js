import { api } from '../utils/api.js';
import { formatCurrency } from '../utils/format.js';
import Chart from 'chart.js/auto';

export function renderDashboard() {
  // Initial skeleton
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Dashboard</h1>
        <p class="page-subtitle">Your financial overview at a glance</p>
      </div>
    </div>

    <div class="summary-grid" id="summary-cards">
      <div class="summary-card" style="--card-accent: var(--accent-green)">
        <div class="label">Total Income</div>
        <div class="value amount amount-credit" id="total-income">—</div>
      </div>
      <div class="summary-card" style="--card-accent: var(--accent-red)">
        <div class="label">Total Expenses</div>
        <div class="value amount amount-debit" id="total-expenses">—</div>
      </div>
      <div class="summary-card" style="--card-accent: var(--accent-teal)">
        <div class="label">Net Balance</div>
        <div class="value amount" id="net-balance">—</div>
      </div>
      <div class="summary-card" style="--card-accent: var(--accent-purple)">
        <div class="label">Transactions</div>
        <div class="value amount" id="tx-count">—</div>
      </div>
    </div>

    <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 24px;">
      <div class="card">
        <div class="card-header"><span class="card-title">Recent Transactions</span></div>
        <div id="recent-transactions"></div>
      </div>
      <div class="card">
        <div class="card-header"><span class="card-title">Accounts</span></div>
        <div id="account-summary"></div>
      </div>
      <div class="card">
        <div class="card-header"><span class="card-title">Spending by Category</span></div>
        <div style="position: relative; height: 300px;">
          <canvas id="category-chart"></canvas>
        </div>
      </div>
      <div class="card">
        <div class="card-header"><span class="card-title">Income vs Expenses (Last 30 Days)</span></div>
        <div style="position: relative; height: 300px;">
          <canvas id="trend-chart"></canvas>
        </div>
      </div>
    </div>
  `;

  // Load data after render
  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'dashboard') return;
    document.removeEventListener('page:mounted', handler);

    try {
      const [transactions, accounts] = await Promise.all([
        api.getTransactions(),
        api.getAccounts(),
      ]);

      // Calculate summaries
      let income = 0, expenses = 0;
      transactions.forEach(t => {
        const amt = parseFloat(t.amount);
        if (t.transactionType === 'CREDIT') income += amt;
        else expenses += amt;
      });

      document.getElementById('total-income').textContent = formatCurrency(income);
      document.getElementById('total-expenses').textContent = formatCurrency(expenses);
      document.getElementById('net-balance').textContent = formatCurrency(income - expenses);
      document.getElementById('tx-count').textContent = transactions.length.toLocaleString();

      // Recent transactions
      const recent = transactions.slice(0, 8);
      const recentEl = document.getElementById('recent-transactions');
      if (recent.length === 0) {
        recentEl.innerHTML = `
          <div class="empty-state">
            <div class="icon">📤</div>
            <h3>No transactions yet</h3>
            <p>Upload a bank statement to get started</p>
          </div>`;
      } else {
        recentEl.innerHTML = `<table class="data-table"><tbody>
          ${recent.map(t => `
            <tr>
              <td style="width:40px"><span class="account-dot" style="background:${getAccountColor(t.accountId, accounts)}"></span></td>
              <td>${t.description}</td>
              <td class="amount ${t.transactionType === 'DEBIT' ? 'amount-debit' : 'amount-credit'}" style="text-align:right">
                ${t.transactionType === 'DEBIT' ? '-' : '+'}${formatCurrency(t.amount)}
              </td>
            </tr>
          `).join('')}
        </tbody></table>`;
      }

      // Account summary
      const accEl = document.getElementById('account-summary');
      if (accounts.length === 0) {
        accEl.innerHTML = `
          <div class="empty-state">
            <div class="icon">🏦</div>
            <h3>No accounts</h3>
            <p>Add a bank account to start tracking</p>
          </div>`;
      } else {
        accEl.innerHTML = accounts.map(a => `
          <div style="display:flex;align-items:center;gap:12px;padding:10px 0;border-bottom:1px solid var(--border-color);">
            <span class="account-dot" style="background:${a.color}"></span>
            <div style="flex:1">
              <div style="font-weight:500">${a.nickname}</div>
              <div class="text-muted" style="font-size:0.8rem">${a.bankName}${a.lastFourDigits ? ' •••• ' + a.lastFourDigits : ''}</div>
            </div>
          </div>
        `).join('');
      }

      // Load Chart Data
      Promise.all([
        api.getSpendingByCategory(),
        api.getSpendingTrend()
      ]).then(([categoryData, trendData]) => {
        renderCategoryChart(categoryData);
        renderTrendChart(trendData);
      }).catch(err => console.error("Chart load error:", err));

    } catch (err) {
      console.error('Dashboard load error:', err);
    }
  }, { once: false });

  return html;
}

function getAccountColor(accountId, accounts) {
  const a = accounts.find(a => a.id === accountId);
  return a ? a.color : '#6b7280';
}

function renderCategoryChart(data) {
  const ctx = document.getElementById('category-chart');
  if (!ctx || data.length === 0) return;
  
  // Custom color palette for charts matching our theme
  const colors = ['#00d4aa', '#8b5cf6', '#f59e0b', '#ef4444', '#3b82f6', '#ec4899', '#06b6d4', '#10b981', '#f97316', '#6366f1'];

  new Chart(ctx, {
    type: 'doughnut',
    data: {
      labels: data.map(d => d.category),
      datasets: [{
        data: data.map(d => d.amount),
        backgroundColor: colors,
        borderWidth: 1,
        borderColor: '#1a1d2e'
      }]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: { position: 'right', labels: { color: '#e8eaf0' } }
      }
    }
  });
}

function renderTrendChart(data) {
  const ctx = document.getElementById('trend-chart');
  if (!ctx || data.length === 0) return;

  new Chart(ctx, {
    type: 'bar',
    data: {
      labels: data.map(d => d.label),
      datasets: [
        {
          label: 'Income',
          data: data.map(d => d.income),
          backgroundColor: '#10b981',
          borderRadius: 4
        },
        {
          label: 'Expenses',
          data: data.map(d => d.expenses),
          backgroundColor: '#ef4444',
          borderRadius: 4
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      scales: {
        y: { ticks: { color: '#8b92a5' }, grid: { color: 'rgba(139, 146, 165, 0.15)' } },
        x: { ticks: { color: '#8b92a5' }, grid: { display: false } }
      },
      plugins: {
        legend: { labels: { color: '#e8eaf0' } }
      }
    }
  });
}
