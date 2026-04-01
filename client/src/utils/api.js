const API_BASE = '';

async function request(method, url, body = null, isFormData = false) {
  const opts = {
    method,
    headers: {},
  };

  if (body && !isFormData) {
    opts.headers['Content-Type'] = 'application/json';
    opts.body = JSON.stringify(body);
  } else if (body && isFormData) {
    opts.body = body;
  }

  const res = await fetch(`${API_BASE}${url}`, opts);
  if (!res.ok) {
    const err = await res.json().catch(() => ({ error: res.statusText }));
    throw new Error(err.error || `Request failed: ${res.status}`);
  }
  if (res.status === 204) return null;
  return res.json();
}

export const api = {
  // Accounts
  getAccounts: () => request('GET', '/api/accounts'),
  createAccount: (data) => request('POST', '/api/accounts', data),
  updateAccount: (id, data) => request('PUT', `/api/accounts/${id}`, data),
  deleteAccount: (id) => request('DELETE', `/api/accounts/${id}`),

  // Uploads
  uploadFile: (accountId, file) => {
    const fd = new FormData();
    fd.append('file', file);
    return request('POST', `/api/accounts/${accountId}/upload`, fd, true);
  },
  uploadText: (accountId, text) =>
    request('POST', `/api/accounts/${accountId}/upload/text`, { text }),

  // Transactions
  getTransactions: (params = {}) => {
    const qs = new URLSearchParams(params).toString();
    return request('GET', `/api/transactions${qs ? '?' + qs : ''}`);
  },
  getDuplicates: () => request('GET', '/api/transactions/duplicates'),
  updateTransaction: (id, data) => request('PATCH', `/api/transactions/${id}`, data),
  resolveDuplicate: (id, action) =>
    request('PATCH', `/api/transactions/${id}/resolve-duplicate`, { action }),

  // Categories
  getCategories: () => request('GET', '/api/categories'),
  createCategory: (data) => request('POST', '/api/categories', data),

  // Analytics
  getSpendingByCategory: (params = {}) => {
    const qs = new URLSearchParams(params).toString();
    return request('GET', `/api/analytics/spending-by-category${qs ? '?' + qs : ''}`);
  },
  getSpendingTrend: (params = {}) => {
    const qs = new URLSearchParams(params).toString();
    return request('GET', `/api/analytics/spending-trend${qs ? '?' + qs : ''}`);
  },

  // Transfers
  getSuggestedTransfers: () => request('GET', '/api/transfers/suggested'),
  resolveTransfer: (id, action) => request('PATCH', `/api/transfers/${id}`, { action }),
};
