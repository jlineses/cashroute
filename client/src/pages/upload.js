import { api } from '../utils/api.js';

export function renderUpload() {
  const html = `
    <div class="page-header">
      <div>
        <h1 class="page-title">Upload Statement</h1>
        <p class="page-subtitle">Upload a PDF, image, or paste text from your bank statement</p>
      </div>
    </div>

    <div class="form-group" style="max-width:400px;margin-bottom:24px;">
      <label class="form-label" for="upload-account">Select Account</label>
      <select class="form-select" id="upload-account" required>
        <option value="">Loading accounts...</option>
      </select>
    </div>

    <div class="upload-layout">
      <div>
        <div class="upload-section">
          <h3>📎 Upload File</h3>
          <div class="dropzone" id="dropzone">
            <div class="icon">📄</div>
            <p>Drag & drop your bank statement here</p>
            <p class="hint">PDF, PNG, JPG — max 50MB</p>
            <input type="file" id="file-input" accept=".pdf,.png,.jpg,.jpeg" hidden />
          </div>
        </div>

        <div class="upload-section">
          <h3>📝 Paste Text</h3>
          <div class="form-group">
            <textarea class="form-textarea" id="text-input" placeholder="Paste your bank statement text here..." rows="6"></textarea>
          </div>
          <button class="btn btn-primary" id="btn-submit-text">Process Text</button>
        </div>
      </div>

      <div>
        <div class="card">
          <div class="card-header"><span class="card-title">Upload Results</span></div>
          <div id="upload-results">
            <div class="empty-state">
              <div class="icon">📤</div>
              <h3>Ready to process</h3>
              <p>Upload a file or paste text to extract transactions</p>
            </div>
          </div>
        </div>
      </div>
    </div>
  `;

  document.addEventListener('page:mounted', async function handler(e) {
    if (e.detail.page !== 'upload') return;
    document.removeEventListener('page:mounted', handler);

    // Load accounts into selector
    try {
      const accounts = await api.getAccounts();
      const select = document.getElementById('upload-account');
      if (accounts.length === 0) {
        select.innerHTML = '<option value="">No accounts — create one first</option>';
      } else {
        select.innerHTML = '<option value="">Choose account...</option>' +
          accounts.map(a => `<option value="${a.id}">${a.nickname} (${a.bankName})</option>`).join('');
      }
    } catch (err) {
      console.error(err);
    }

    // Dropzone
    const dropzone = document.getElementById('dropzone');
    const fileInput = document.getElementById('file-input');

    dropzone?.addEventListener('click', () => fileInput?.click());
    dropzone?.addEventListener('dragover', (e) => { e.preventDefault(); dropzone.classList.add('dragover'); });
    dropzone?.addEventListener('dragleave', () => dropzone.classList.remove('dragover'));
    dropzone?.addEventListener('drop', (e) => {
      e.preventDefault();
      dropzone.classList.remove('dragover');
      if (e.dataTransfer.files.length > 0) handleFileUpload(e.dataTransfer.files[0]);
    });
    fileInput?.addEventListener('change', (e) => {
      if (e.target.files.length > 0) handleFileUpload(e.target.files[0]);
    });

    // Text submit
    document.getElementById('btn-submit-text')?.addEventListener('click', handleTextSubmit);
  }, { once: false });

  return html;
}

async function handleFileUpload(file) {
  const accountId = document.getElementById('upload-account')?.value;
  if (!accountId) {
    window.showToast('Please select an account first', 'error');
    return;
  }

  showProcessing();

  try {
    const result = await api.uploadFile(accountId, file);
    showResult(result);
  } catch (err) {
    showError(err.message);
  }
}

async function handleTextSubmit() {
  const accountId = document.getElementById('upload-account')?.value;
  const text = document.getElementById('text-input')?.value;

  if (!accountId) {
    window.showToast('Please select an account first', 'error');
    return;
  }
  if (!text?.trim()) {
    window.showToast('Please enter some text', 'error');
    return;
  }

  showProcessing();

  try {
    const result = await api.uploadText(accountId, text);
    showResult(result);
  } catch (err) {
    showError(err.message);
  }
}

function showProcessing() {
  const el = document.getElementById('upload-results');
  if (el) {
    el.innerHTML = `
      <div class="loading-overlay" style="flex-direction:column;gap:16px;">
        <div class="spinner"></div>
        <span>Processing with AI...</span>
        <span class="text-muted" style="font-size:0.8rem;">This may take a moment depending on the document size</span>
      </div>`;
  }
}

function showResult(result) {
  const el = document.getElementById('upload-results');
  if (!el) return;

  el.innerHTML = `
    <div style="text-align:center;padding:24px;">
      <div style="font-size:2.5rem;margin-bottom:12px;">✅</div>
      <h3 style="color:var(--accent-green);margin-bottom:16px;">Processing Complete</h3>
      <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:12px;">
        <div>
          <div class="text-muted" style="font-size:0.75rem;text-transform:uppercase;">New</div>
          <div class="amount" style="font-size:1.4rem;color:var(--accent-green);">${result.newCount}</div>
        </div>
        <div>
          <div class="text-muted" style="font-size:0.75rem;text-transform:uppercase;">Duplicates</div>
          <div class="amount" style="font-size:1.4rem;color:var(--accent-amber);">${result.duplicateCount}</div>
        </div>
        <div>
          <div class="text-muted" style="font-size:0.75rem;text-transform:uppercase;">Transfers</div>
          <div class="amount" style="font-size:1.4rem;color:var(--accent-purple);">${result.transferCount}</div>
        </div>
      </div>
      <p class="text-secondary" style="margin-top:16px;font-size:0.85rem;">${result.message}</p>
    </div>`;

  window.showToast(`${result.newCount} new transactions processed`, 'success');
}

function showError(message) {
  const el = document.getElementById('upload-results');
  if (el) {
    el.innerHTML = `
      <div style="text-align:center;padding:24px;">
        <div style="font-size:2.5rem;margin-bottom:12px;">❌</div>
        <h3 style="color:var(--accent-red);margin-bottom:8px;">Processing Failed</h3>
        <p class="text-secondary">${message}</p>
      </div>`;
  }
  window.showToast('Upload failed: ' + message, 'error');
}
