import { renderNavbar } from './components/navbar.js';
import { renderDashboard } from './pages/dashboard.js';
import { renderAccounts } from './pages/accounts.js';
import { renderUpload } from './pages/upload.js';
import { renderTransactions } from './pages/transactions.js';
import { renderDuplicates } from './pages/duplicates.js';
import { renderTransfers } from './pages/transfers.js';

let currentPage = 'dashboard';

const pages = {
  dashboard: renderDashboard,
  accounts: renderAccounts,
  upload: renderUpload,
  transactions: renderTransactions,
  duplicates: renderDuplicates,
  transfers: renderTransfers,
  settings: () => `
    <div class="page-header">
      <div><h1 class="page-title">Settings</h1>
      <p class="page-subtitle">Configure your FinancialTrap instance</p></div>
    </div>
    <div class="card">
      <p class="text-secondary">Settings page coming in Phase 2. AI configuration, category management, and profile settings will be available here.</p>
    </div>
  `,
};

function navigate(page) {
  currentPage = page;
  render();
}

async function render() {
  const sidebar = document.getElementById('sidebar');
  const container = document.getElementById('page-container');

  // Render sidebar
  sidebar.innerHTML = renderNavbar(currentPage, navigate);

  // Attach nav click handlers
  sidebar.querySelectorAll('.nav-link').forEach(link => {
    link.addEventListener('click', () => {
      const page = link.dataset.page;
      navigate(page);
    });
  });

  // Render page content
  const pageRenderer = pages[currentPage];
  if (typeof pageRenderer === 'function') {
    const result = pageRenderer(navigate);
    if (typeof result === 'string') {
      container.innerHTML = result;
    } else if (result instanceof Promise) {
      container.innerHTML = '<div class="loading-overlay"><div class="spinner"></div><span>Loading...</span></div>';
      const html = await result;
      if (currentPage === page) return; // Page changed while loading
      container.innerHTML = html;
    }
  }

  // Run page init hooks after DOM update
  requestAnimationFrame(() => {
    const event = new CustomEvent('page:mounted', { detail: { page: currentPage, navigate } });
    document.dispatchEvent(event);
  });
}

// Listen for page mount events from page modules
document.addEventListener('page:init', (e) => {
  if (e.detail?.page === currentPage) {
    render();
  }
});

// Toast helper
window.showToast = function(message, type = 'info') {
  let container = document.querySelector('.toast-container');
  if (!container) {
    container = document.createElement('div');
    container.className = 'toast-container';
    document.body.appendChild(container);
  }
  const toast = document.createElement('div');
  toast.className = `toast ${type}`;
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(() => toast.remove(), 4000);
};

// Initial render
render();
