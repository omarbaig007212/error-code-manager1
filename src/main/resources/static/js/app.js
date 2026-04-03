const API_URL = '/api';

let errorCodeModal;

// ---- State ------------------------------------------------------------------
let selectedProductId   = null;
let selectedVersionId   = null;
let allErrorCodes       = [];
let filteredErrorCodes  = [];
let allVersions         = [];
let searchResults       = [];

let currentPage         = 1;
const ITEMS_PER_PAGE    = 10;

let searchCurrentPage   = 1;
const SEARCH_ITEMS_PER_PAGE = 10;

let sortCol = null;
let sortAsc = true;

// =============================================================================
// INIT
// =============================================================================
document.addEventListener('DOMContentLoaded', () => {
    errorCodeModal = new bootstrap.Modal(document.getElementById('errorCodeModal'));

    // ---- Universal ID Search ------------------------------------------------
    document.getElementById('universal-search-btn').addEventListener('click', performUniversalSearch);
    document.getElementById('universal-search-input').addEventListener('keyup', e => {
        if (e.key === 'Enter') performUniversalSearch();
    });
    document.getElementById('universal-search-clear').addEventListener('click', clearUniversalSearch);
    document.getElementById('universal-results-close').addEventListener('click', () => {
        document.getElementById('universal-results-wrapper').style.display = 'none';
    });

    // ---- Quick filter -------------------------------------------------------
    document.getElementById('filter-button').addEventListener('click', filterErrorCodes);
    document.getElementById('filter-input').addEventListener('keyup', e => {
        if (e.key === 'Enter') filterErrorCodes();
    });
    document.getElementById('clear-filter-button').addEventListener('click', () => {
        document.getElementById('filter-input').value = '';
        currentPage = 1;
        filteredErrorCodes = [...allErrorCodes];
        displayErrorCodesTable(filteredErrorCodes);
    });

    // ---- Column sorting -----------------------------------------------------
    document.querySelectorAll('.sortable[data-col]').forEach(th => {
        th.addEventListener('click', () => {
            const col = th.dataset.col;
            sortAsc = sortCol === col ? !sortAsc : true;
            sortCol = col;
            const sorted = [...filteredErrorCodes].sort((a, b) => {
                const av = (a[col] || '').toString().toLowerCase();
                const bv = (b[col] || '').toString().toLowerCase();
                return sortAsc ? av.localeCompare(bv) : bv.localeCompare(av);
            });
            displayErrorCodesTable(sorted);
        });
    });

    // ---- Pagination — error codes -------------------------------------------
    document.getElementById('prevPage').addEventListener('click', () => {
        if (currentPage > 1) { currentPage--; displayErrorCodesTable(filteredErrorCodes); }
    });
    document.getElementById('nextPage').addEventListener('click', () => {
        if (currentPage < Math.ceil(filteredErrorCodes.length / ITEMS_PER_PAGE)) {
            currentPage++; displayErrorCodesTable(filteredErrorCodes);
        }
    });

    // ---- Pagination — search results ----------------------------------------
    document.getElementById('searchPrevPage').addEventListener('click', () => {
        if (searchCurrentPage > 1) { searchCurrentPage--; displaySearchResults(searchResults); }
    });
    document.getElementById('searchNextPage').addEventListener('click', () => {
        if (searchCurrentPage < Math.ceil(searchResults.length / SEARCH_ITEMS_PER_PAGE)) {
            searchCurrentPage++; displaySearchResults(searchResults);
        }
    });

    // ---- Advanced search controls -------------------------------------------
    document.getElementById('searchButton').addEventListener('click', performSearch);
    document.getElementById('clearSearchButton').addEventListener('click', clearSearch);
    document.getElementById('toggleAdvanced').addEventListener('click', e => {
        e.preventDefault();
        toggleAdvancedOptions();
    });
    document.getElementById('searchType').addEventListener('change', updateSearchPlaceholder);

    // ---- Chevron for Error Codes collapse -----------------------------------
    // The chevron lives in the title bar, which IS the collapse trigger.
    // The filter bar below it is NOT part of the trigger at all (separate DOM element).
    const ecCollapse = document.getElementById('errorCodesContent');
    const chevron    = document.getElementById('ec-chevron');
    if (ecCollapse && chevron) {
        ecCollapse.addEventListener('show.bs.collapse', () => {
            chevron.className = 'bi bi-chevron-up ms-auto';
        });
        ecCollapse.addEventListener('hide.bs.collapse', () => {
            chevron.className = 'bi bi-chevron-down ms-auto';
        });
    }

    // Boot
    checkApiHealth();
    loadProducts();
    loadAllVersions();
});

// =============================================================================
// UNIVERSAL ID SEARCH
// Searches by internal numeric ID AND by errorCodeId string across ALL records.
// Results show in the inline table inside the blue hero bar.
// =============================================================================
async function performUniversalSearch() {
    const query = document.getElementById('universal-search-input').value.trim();
    if (!query) {
        showToast('info', 'Please enter an ID or Error Code ID to search.');
        return;
    }

    const wrapper  = document.getElementById('universal-results-wrapper');
    const tbody    = document.getElementById('universal-results-body');
    const label    = document.getElementById('universal-results-label');

    wrapper.style.display = 'block';
    tbody.innerHTML = `<tr><td colspan="8" class="text-center py-3">${spinnerHtml('sm')} Searching…</td></tr>`;
    label.textContent = `Searching for "${query}"…`;

    try {
        const results = [];

        // Strategy 1: try exact match by internal numeric ID
        const numId = parseInt(query, 10);
        if (!isNaN(numId)) {
            try {
                const res = await fetch(`${API_URL}/errorCodes/${numId}`);
                if (res.ok) {
                    const ec = await res.json();
                    // Make sure we didn't accidentally match an errorCodeId that parses as int
                    if (ec && ec.id === numId) {
                        results.push(ec);
                    }
                }
            } catch (_) { /* not found by numeric ID, continue */ }
        }

        // Strategy 2: search by errorCodeId (partial match across all records)
        // We fetch all records and filter client-side so partial matches work too
        const allRes  = await apiFetch(`${API_URL}/errorCodes`);
        const lowerQ  = query.toLowerCase();

        allRes.forEach(ec => {
            const matchesId      = ec.id !== undefined && String(ec.id) === query;
            const matchesEcId    = ec.errorCodeId && ec.errorCodeId.toLowerCase().includes(lowerQ);

            if ((matchesId || matchesEcId) && !results.find(r => r.id === ec.id)) {
                results.push(ec);
            }
        });

        if (!results.length) {
            tbody.innerHTML = `<tr><td colspan="8" class="text-center text-muted py-3">
                No records found matching "<strong>${escHtml(query)}</strong>"
            </td></tr>`;
            label.textContent = `No results for "${query}"`;
            return;
        }

        label.textContent = `${results.length} result(s) for "${query}"`;
        tbody.innerHTML = results.map((ec, i) => `
            <tr class="error-code-row" data-error-code-id="${escHtml(ec.errorCodeId)}" style="cursor:pointer">
                <td class="text-muted">${i + 1}</td>
                <td><span class="badge bg-secondary">${ec.id ?? '—'}</span></td>
                <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
                <td>${escHtml(ec.conditionId) || '—'}</td>
                <td><small>${escHtml(ec.component) || '—'}</small></td>
                <td>${severityBadge(ec.severity)}</td>
                <td>${callhomeBadge(ec.callhome)}</td>
                <td>${escHtml(ec.alertName) || '—'}</td>
            </tr>`).join('');

        // Click any row to open detail modal
        tbody.querySelectorAll('.error-code-row').forEach(row => {
            row.addEventListener('click', () => showErrorCodeDetails(row.dataset.errorCodeId));
        });

    } catch (err) {
        tbody.innerHTML = `<tr><td colspan="8" class="text-center text-danger py-3">Search failed: ${err.message}</td></tr>`;
        showToast('danger', 'Universal search failed.');
    }
}

function clearUniversalSearch() {
    document.getElementById('universal-search-input').value = '';
    document.getElementById('universal-results-wrapper').style.display = 'none';
}

// =============================================================================
// API HEALTH CHECK
// =============================================================================
async function checkApiHealth() {
    const el = document.getElementById('nav-status');
    try {
        const res = await fetch('/actuator/health', { signal: AbortSignal.timeout(4000) });
        el.innerHTML = res.ok
            ? '<span class="status-dot online"></span>API Online'
            : '<span class="status-dot offline"></span>API Degraded';
    } catch {
        el.innerHTML = '<span class="status-dot offline"></span>API Offline';
    }
}

// =============================================================================
// PRODUCTS
// =============================================================================
async function loadProducts() {
    try {
        const products = await apiFetch(`${API_URL}/products`);
        displayProducts(products);
        document.getElementById('product-count').textContent = products.length;
    } catch (err) {
        document.getElementById('product-list').innerHTML =
            `<div class="alert alert-danger m-2 py-2 small">Failed to load products: ${err.message}</div>`;
        showToast('danger', 'Could not load products.');
    }
}

function displayProducts(products) {
    const list = document.getElementById('product-list');
    if (!products.length) {
        list.innerHTML = '<p class="empty-state text-center">No products found</p>';
        return;
    }
    list.innerHTML = products.map(p => `
        <a href="#" class="list-group-item list-group-item-action product-item"
           data-product-id="${p.productId}">
            <i class="bi bi-box me-2 text-primary"></i>${escHtml(p.name)}
        </a>`).join('');

    list.querySelectorAll('.product-item').forEach(item => {
        item.addEventListener('click', e => {
            e.preventDefault();
            list.querySelectorAll('.product-item').forEach(p => p.classList.remove('active'));
            item.classList.add('active');
            selectedProductId = item.dataset.productId;
            clearVersions();
            clearErrorCodes();
            loadVersions(selectedProductId);
        });
    });
}

// =============================================================================
// VERSIONS
// =============================================================================
async function loadVersions(productId) {
    const container = document.getElementById('versions-container');
    container.innerHTML = spinnerHtml();
    try {
        const versions = await apiFetch(`${API_URL}/versions/product/${productId}`);
        displayVersions(versions);
        document.getElementById('version-count').textContent = versions.length;
    } catch (err) {
        container.innerHTML =
            `<div class="alert alert-danger m-2 py-2 small">Failed to load versions: ${err.message}</div>`;
        showToast('danger', 'Could not load versions.');
    }
}

function displayVersions(versions) {
    const container = document.getElementById('versions-container');
    if (!versions.length) {
        container.innerHTML = '<p class="empty-state text-center">No versions found</p>';
        return;
    }
    container.innerHTML = '<div class="list-group">' +
        versions.map(v => `
            <a href="#" class="list-group-item list-group-item-action version-item"
               data-version-id="${v.versionId}">
                <i class="bi bi-tag me-2 text-secondary"></i>Version ${escHtml(v.versionNumber)}
            </a>`).join('') +
        '</div>';

    container.querySelectorAll('.version-item').forEach(item => {
        item.addEventListener('click', e => {
            e.preventDefault();
            container.querySelectorAll('.version-item').forEach(v => v.classList.remove('active'));
            item.classList.add('active');
            selectedVersionId = item.dataset.versionId;
            loadErrorCodes(selectedVersionId);
        });
    });
}

async function loadAllVersions() {
    try {
        allVersions = await apiFetch(`${API_URL}/versions`);
        populateVersionFilter();
    } catch (err) {
        console.warn('Could not load versions for filter dropdown:', err.message);
    }
}

function populateVersionFilter() {
    document.getElementById('versionFilter').innerHTML =
        '<option value="">All Versions</option>' +
        allVersions.map(v => `<option value="${v.versionId}">
            Version ${escHtml(v.versionNumber)}${v.product ? ' — ' + escHtml(v.product.name) : ''}
        </option>`).join('');
}

// =============================================================================
// ERROR CODES (version panel)
// =============================================================================
async function loadErrorCodes(versionId) {
    const info = document.getElementById('error-codes-info');
    info.innerHTML = spinnerHtml('sm');
    document.getElementById('error-codes-table').innerHTML =
        '<tr><td colspan="8" class="text-center text-muted py-3">Loading…</td></tr>';

    try {
        allErrorCodes      = await apiFetch(`${API_URL}/errorCodes/byVersionId/${versionId}`);
        filteredErrorCodes = [...allErrorCodes];
        currentPage        = 1;

        document.getElementById('ec-count-badge').textContent = allErrorCodes.length;

        info.innerHTML = allErrorCodes.length
            ? `<div class="alert alert-info py-1 small m-2 mb-0">
                   <i class="bi bi-info-circle me-1"></i>
                   ${allErrorCodes.length} error code(s) for this version.
               </div>`
            : '<p class="empty-state text-center small">No error codes for this version.</p>';

        displayErrorCodesTable(filteredErrorCodes);
    } catch (err) {
        info.innerHTML = `<div class="alert alert-danger m-2 py-2 small">Failed to load: ${err.message}</div>`;
        document.getElementById('error-codes-table').innerHTML =
            `<tr><td colspan="8" class="text-center text-danger">Failed to load error codes</td></tr>`;
        showToast('danger', 'Could not load error codes.');
    }
}

function displayErrorCodesTable(codes) {
    filteredErrorCodes   = codes;
    const tbody          = document.getElementById('error-codes-table');
    const totalPages     = Math.ceil(codes.length / ITEMS_PER_PAGE) || 1;
    if (currentPage > totalPages) currentPage = totalPages;

    document.getElementById('prevPage').disabled = currentPage === 1;
    document.getElementById('nextPage').disabled = currentPage === totalPages;

    const start = (currentPage - 1) * ITEMS_PER_PAGE;
    const end   = Math.min(start + ITEMS_PER_PAGE, codes.length);
    document.getElementById('ec-page-info').textContent =
        codes.length ? `Showing ${start + 1}–${end} of ${codes.length}` : '–';

    if (!codes.length) {
        tbody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No error codes found</td></tr>';
        return;
    }

    tbody.innerHTML = codes.slice(start, end).map((ec, i) => `
        <tr class="error-code-row" data-error-code-id="${escHtml(ec.errorCodeId)}">
            <td class="text-muted">${start + i + 1}</td>
            <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
            <td>${escHtml(ec.conditionId) || '—'}</td>
            <td><small>${escHtml(ec.component) || '—'}</small></td>
            <td>${severityBadge(ec.severity)}</td>
            <td>${callhomeBadge(ec.callhome)}</td>
            <td>${escHtml(ec.alertName) || '—'}</td>
            <td class="text-muted"><small>${escHtml(truncate(ec.description, 60)) || '—'}</small></td>
        </tr>`).join('');

    tbody.querySelectorAll('.error-code-row').forEach(row => {
        row.addEventListener('click', () => showErrorCodeDetails(row.dataset.errorCodeId));
    });
}

function filterErrorCodes() {
    const q = document.getElementById('filter-input').value.trim().toLowerCase();
    currentPage = 1;
    filteredErrorCodes = !q ? [...allErrorCodes] : allErrorCodes.filter(ec =>
        ['errorCodeId','conditionId','component','severity','alertName','description']
            .some(f => ec[f] && ec[f].toLowerCase().includes(q))
    );
    displayErrorCodesTable(filteredErrorCodes);
}

// =============================================================================
// ERROR CODE DETAIL MODAL
// =============================================================================
async function showErrorCodeDetails(errorCodeId) {
    const content = document.getElementById('errorcode-detail-content');
    content.innerHTML = spinnerHtml();
    errorCodeModal.show();

    try {
        const data = await apiFetch(`${API_URL}/errorCodes/findByErrorCodeId/${encodeURIComponent(errorCodeId)}`);
        const ec   = Array.isArray(data) ? data[0] : data;
        if (!ec) throw new Error('No data returned');
        displayErrorCodeDetails(ec);
    } catch (err) {
        content.innerHTML = `<div class="alert alert-danger">Could not load details: ${err.message}</div>`;
    }
}

function displayErrorCodeDetails(ec) {
    const content = document.getElementById('errorcode-detail-content');
    const rows = [
        ['Internal ID',       `<span class="badge bg-secondary">${ec.id ?? '—'}</span>`],
        ['Error Code ID',     `<code class="text-primary fs-6">${escHtml(ec.errorCodeId)}</code>`],
        ['Condition ID',      escHtml(ec.conditionId)],
        ['Component',         escHtml(ec.component)],
        ['Severity',          severityBadge(ec.severity)],
        ['Call Home',         callhomeBadge(ec.callhome)],
        ['Alert Name',        `<strong>${escHtml(ec.alertName)}</strong>`],
        ['Event Source',      escHtml(ec.eventSource)],
        ['Alert Type',        escHtml(ec.alertType)],
        ['Description',       escHtml(ec.description)],
        ['Root Cause (RCA)',  escHtml(ec.rca)],
        ['Corrective Action', escHtml(ec.correctiveAction)],
    ];
    content.innerHTML = `
        <table class="table table-bordered detail-table mb-0">
            <tbody>
                ${rows.map(([k, v]) => `
                    <tr>
                        <th class="table-light" style="width:30%;vertical-align:top">${k}</th>
                        <td style="vertical-align:top;word-break:break-word">${v || '<span class="text-muted">N/A</span>'}</td>
                    </tr>`).join('')}
            </tbody>
        </table>`;
}

// =============================================================================
// ADVANCED SEARCH
// =============================================================================
function toggleAdvancedOptions() {
    const opts   = document.getElementById('advancedOptions');
    const toggle = document.getElementById('toggleAdvanced');
    const shown  = opts.style.display !== 'none';
    opts.style.display = shown ? 'none' : 'flex';
    toggle.textContent = shown ? 'Show Advanced Options' : 'Hide Advanced Options';
}

function updateSearchPlaceholder() {
    const map = {
        all:         'Enter any keyword, code, or component…',
        errorCodeId: 'Enter exact Error Code ID…',
        condition:   'Enter Condition ID (e.g. DRIVE-001)…',
        component:   'Enter component name…',
        version:     'Select a version from the Version filter below…',
    };
    document.getElementById('searchQuery').placeholder =
        map[document.getElementById('searchType').value] || 'Enter search terms…';
}

async function performSearch() {
    searchCurrentPage = 1;
    const searchType   = document.getElementById('searchType').value;
    const searchQuery  = document.getElementById('searchQuery').value.trim();
    const severityFilt = document.getElementById('severityFilter').value;
    const callhomeFilt = document.getElementById('callhomeFilter').value;
    const versionFilt  = document.getElementById('versionFilter').value;

    const tbody = document.getElementById('searchResultsList');
    tbody.innerHTML = `<tr><td colspan="8" class="text-center py-3">${spinnerHtml('sm')} Searching…</td></tr>`;
    document.getElementById('searchResultsCount').textContent = '';

    try {
        let errorCodes = [];

        if (searchType === 'errorCodeId' && searchQuery) {
            const res  = await apiFetch(`${API_URL}/errorCodes/findByErrorCodeId/${encodeURIComponent(searchQuery)}`);
            errorCodes = Array.isArray(res) ? res : [res];
        } else if (searchType === 'condition' && searchQuery) {
            errorCodes = await apiFetch(`${API_URL}/errorCodes/byConditionId?conditionId=${encodeURIComponent(searchQuery)}`);
        } else if (searchType === 'component' && searchQuery) {
            errorCodes = await apiFetch(`${API_URL}/errorCodes/byComponent?component=${encodeURIComponent(searchQuery)}`);
        } else if (searchType === 'version' && versionFilt) {
            errorCodes = await apiFetch(`${API_URL}/errorCodes/byVersionId/${encodeURIComponent(versionFilt)}`);
        } else {
            errorCodes = await apiFetch(`${API_URL}/errorCodes`);
        }

        // Client-side filters
        if (searchQuery && searchType === 'all') {
            const q = searchQuery.toLowerCase();
            errorCodes = errorCodes.filter(ec =>
                ['errorCodeId','conditionId','component','alertName','description','severity','eventSource','alertType']
                    .some(f => ec[f] && ec[f].toLowerCase().includes(q))
            );
        }
        if (severityFilt)  errorCodes = errorCodes.filter(ec => ec.severity  === severityFilt);
        if (callhomeFilt)  errorCodes = errorCodes.filter(ec => ec.callhome  === callhomeFilt);
        if (versionFilt && searchType !== 'version') {
            const vcodes = await apiFetch(`${API_URL}/errorCodes/byVersionId/${encodeURIComponent(versionFilt)}`);
            const vids   = new Set(vcodes.map(c => c.errorCodeId));
            errorCodes   = errorCodes.filter(ec => vids.has(ec.errorCodeId));
        }

        searchResults = errorCodes;
        displaySearchResults(searchResults);
        document.getElementById('searchResultsCount').textContent = `${searchResults.length} result(s)`;

    } catch (err) {
        tbody.innerHTML = `<tr><td colspan="8" class="text-center text-danger py-3">Search failed: ${err.message}</td></tr>`;
        showToast('danger', 'Search failed. Please try again.');
    }
}

function displaySearchResults(results) {
    const tbody      = document.getElementById('searchResultsList');
    const totalPages = Math.ceil(results.length / SEARCH_ITEMS_PER_PAGE) || 1;
    if (searchCurrentPage > totalPages) searchCurrentPage = totalPages;

    document.getElementById('searchPrevPage').disabled = searchCurrentPage === 1;
    document.getElementById('searchNextPage').disabled = searchCurrentPage === totalPages;

    const start = (searchCurrentPage - 1) * SEARCH_ITEMS_PER_PAGE;
    const end   = Math.min(start + SEARCH_ITEMS_PER_PAGE, results.length);
    document.getElementById('search-page-info').textContent =
        results.length ? `Showing ${start + 1}–${end} of ${results.length}` : '–';

    if (!results.length) {
        tbody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">No results found</td></tr>';
        return;
    }

    tbody.innerHTML = results.slice(start, end).map((ec, i) => `
        <tr class="error-code-row" data-error-code-id="${escHtml(ec.errorCodeId)}">
            <td class="text-muted">${start + i + 1}</td>
            <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
            <td>${escHtml(ec.conditionId) || '—'}</td>
            <td><small>${escHtml(ec.component) || '—'}</small></td>
            <td>${severityBadge(ec.severity)}</td>
            <td>${callhomeBadge(ec.callhome)}</td>
            <td>${escHtml(ec.alertName) || '—'}</td>
            <td class="text-muted"><small>${escHtml(truncate(ec.description, 60)) || '—'}</small></td>
        </tr>`).join('');

    tbody.querySelectorAll('.error-code-row').forEach(row => {
        row.addEventListener('click', () => showErrorCodeDetails(row.dataset.errorCodeId));
    });
}

function clearSearch() {
    ['searchQuery','severityFilter','callhomeFilter','versionFilter'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.value = '';
    });
    searchResults     = [];
    searchCurrentPage = 1;
    document.getElementById('searchResultsList').innerHTML =
        '<tr><td colspan="8" class="text-center text-muted py-4">Use the search above to find error codes</td></tr>';
    document.getElementById('searchResultsCount').textContent = '';
    document.getElementById('search-page-info').textContent  = '–';
}

// =============================================================================
// HELPERS
// =============================================================================
function clearVersions() {
    document.getElementById('versions-container').innerHTML =
        '<p class="empty-state text-center"><i class="bi bi-arrow-left-circle me-1"></i>Select a product</p>';
    document.getElementById('version-count').textContent = '0';
}

function clearErrorCodes() {
    allErrorCodes = filteredErrorCodes = [];
    currentPage   = 1;
    document.getElementById('error-codes-info').innerHTML    = '';
    document.getElementById('error-codes-table').innerHTML   =
        '<tr><td colspan="8" class="text-center text-muted py-4">Select a version to view its error codes</td></tr>';
    document.getElementById('ec-count-badge').textContent    = '';
    document.getElementById('ec-page-info').textContent      = '–';
    document.getElementById('prevPage').disabled             = true;
    document.getElementById('nextPage').disabled             = true;
}

async function apiFetch(url) {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
}

function severityBadge(sev) {
    const s   = (sev || '').toLowerCase();
    const cls = ['critical','error','warning','info'].includes(s) ? s : 'unknown';
    return `<span class="badge severity-${cls}">${escHtml(sev) || 'N/A'}</span>`;
}

function callhomeBadge(val) {
    return (val || '').toUpperCase() === 'YES'
        ? '<span class="callhome-yes">YES</span>'
        : '<span class="callhome-no">NO</span>';
}

function truncate(text, max) {
    if (!text) return '';
    return text.length > max ? text.slice(0, max) + '…' : text;
}

function escHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str)
        .replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;')
        .replace(/"/g,'&quot;').replace(/'/g,'&#039;');
}

function spinnerHtml(size = '') {
    const cls = size === 'sm' ? 'spinner-border-sm' : '';
    return `<div class="text-center py-2">
        <div class="spinner-border ${cls} text-primary" role="status">
            <span class="visually-hidden">Loading…</span>
        </div>
    </div>`;
}

function showToast(type, message) {
    const container = document.getElementById('toastContainer');
    const id = `toast-${Date.now()}`;
    const icons = { success:'bi-check-circle-fill', danger:'bi-exclamation-triangle-fill', info:'bi-info-circle-fill' };
    container.insertAdjacentHTML('beforeend', `
        <div id="${id}" class="toast align-items-center text-bg-${type} border-0" role="alert">
            <div class="d-flex">
                <div class="toast-body">
                    <i class="bi ${icons[type] || 'bi-bell-fill'} me-2"></i>${message}
                </div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast"></button>
            </div>
        </div>`);
    const el = document.getElementById(id);
    const toast = new bootstrap.Toast(el, { delay: 4000 });
    toast.show();
    el.addEventListener('hidden.bs.toast', () => el.remove());
}
