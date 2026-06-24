'use strict';
const API = '/api';

// ── State ────────────────────────────────────────────────────────────────────
let ecModal;
let selectedProductId = null;
let selectedVersionId = null;
let allErrorCodes     = [];
let filteredCodes     = [];
let ecPage            = 1;
const EC_PAGE_SIZE    = 10;
let sortCol = null;
let sortAsc = true;
let activeMode = 'CONTAINS';

// ── Enum filter options ───────────────────────────────────────────────────────
const ENUM_FILTERS = {
    severity:     { label: 'Severity',      values: ['CRITICAL','ERROR','WARNING','INFO'] },
    callhome:     { label: 'Call Home',     values: ['YES','NO'] },
    // obsoleteEvent:{ label: 'Obsolete',      values: ['YES','NO'] },
    // defaultEvent: { label: 'Default Event', values: ['TRUE','FALSE'] },
    // eventSource:  { label: 'Event Source',  values: ['CLUSTER','DIRECTOR','SYSTEM'] },
    // alertType:    { label: 'Alert Type',    values: ['Operational','Alarm'] },
};
// active selections per field — empty Set = no filter (match all)
const activeEnumFilters = Object.fromEntries(
    Object.keys(ENUM_FILTERS).map(k => [k, new Set()])
);

// ── Mode definitions ─────────────────────────────────────────────────────────
const MODES = [
    {
        id: 'CONTAINS',
        name: 'Contains',
        pattern: '…abc…',
        desc: 'word appears anywhere',
        hint: '<strong>Contains</strong> — finds records where any part of the field includes your term. Case-insensitive.',
        when: 'Best for most searches — use when you remember part of a word, description, or code.',
        examples: ['memory', 'DIRECTOR', 'threshold', 'CRITICAL'],
    },
    {
        id: 'EXACT',
        name: 'Exact',
        pattern: '=abc',
        desc: 'must equal exactly',
        hint: '<strong>Exact</strong> — field must exactly equal your term (case-insensitive). Partial words will not match.',
        when: 'Use for severity levels (<code>CRITICAL</code>), sources (<code>DIRECTOR</code>), or types (<code>Alarm</code>).',
        examples: ['CRITICAL', 'WARNING', 'DIRECTOR', 'Alarm'],
    },
    // {
    //     id: 'WILDCARD',
    //     name: 'Wildcard',
    //     pattern: 'a*b?c',
    //     desc: '* = any chars, ? = one char',
    //     hint: '<strong>Wildcard</strong> — <code>*</code> matches any sequence of characters; <code>?</code> matches exactly one character. Literal <code>%</code> and <code>_</code> in your term are treated as plain text.',
    //     when: 'Use when you know a pattern — e.g. <code>v7?-1</code> matches v70-1 and v71-1.',
    //     examples: ['v7*', 'v7?-1', '*memory*', '*Alarm'],
    // },
    // {
    //     id: 'REGEX',
    //     name: 'Regex',
    //     pattern: '/ab+c/',
    //     desc: 'full Java regex pattern',
    //     hint: '<strong>Regex</strong> — full Java regex via <code>REGEXP_LIKE</code>. <strong>Case-sensitive by default</strong> — prepend <code>(?i)</code> for case-insensitive matching. An invalid pattern returns a 400 error.',
    //     when: 'Use for complex patterns: ranges, optional parts, alternation. E.g. <code>v7[01]-\\d+</code> matches all v70 and v71 codes.',
    //     examples: ['(?i)crit(ical)?', 'v7[01]-\\d+', '(?i)dir.*port', '^DIRECTOR$'],
    // },
];

// ── Init ─────────────────────────────────────────────────────────────────────
document.addEventListener('DOMContentLoaded', () => {
    ecModal = new bootstrap.Modal(document.getElementById('ec-modal'));

    buildModeCards();
    buildEnumFilterTabs();

    // Search
    on('search-btn', 'click', runSearch);
    on('search-input', 'keyup', e => { if (e.key === 'Enter') runSearch(); });
    on('search-clear-btn', 'click', clearSearch);
    on('results-close-btn', 'click', clearSearch);

    // Quick ID lookup toggle
    on('quick-lookup-toggle', 'click', () => {
        const bar = document.getElementById('quick-lookup-bar');
        bar.classList.toggle('d-none');
        document.getElementById('qid-input').focus();
    });
    on('qid-btn', 'click', runQuickLookup);
    on('qid-input', 'keyup', e => { if (e.key === 'Enter') runQuickLookup(); });
    on('qid-clear-btn', 'click', clearQuickLookup);

    // Error codes filter
    on('ec-filter-btn', 'click', filterEcTable);
    on('ec-filter-input', 'keyup', e => { if (e.key === 'Enter') filterEcTable(); });
    on('ec-filter-clear-btn', 'click', () => {
        byId('ec-filter-input').value = '';
        ecPage = 1;
        filteredCodes = [...allErrorCodes];
        renderEcTable();
    });

    // Column sort
    document.querySelectorAll('.sortable[data-col]').forEach(th => {
        th.addEventListener('click', () => {
            const col = th.dataset.col;
            sortAsc = sortCol === col ? !sortAsc : true;
            sortCol = col;
            const sorted = [...filteredCodes].sort((a, b) => {
                const av = (a[col] || '').toLowerCase();
                const bv = (b[col] || '').toLowerCase();
                return sortAsc ? av.localeCompare(bv) : bv.localeCompare(av);
            });
            renderEcTable(sorted);
        });
    });

    // Pagination
    on('ec-prev-btn', 'click', () => { if (ecPage > 1) { ecPage--; renderEcTable(); } });
    on('ec-next-btn', 'click', () => {
        if (ecPage < Math.ceil(filteredCodes.length / EC_PAGE_SIZE)) { ecPage++; renderEcTable(); }
    });

    // Collapse chevron
    const ecBody = document.getElementById('ec-body');
    if (ecBody) {
        ecBody.addEventListener('show.bs.collapse', () => {
            byId('ec-chevron').className = 'bi bi-chevron-up ms-auto';
        });
        ecBody.addEventListener('hide.bs.collapse', () => {
            byId('ec-chevron').className = 'bi bi-chevron-down ms-auto';
        });
    }

    // Keyboard shortcut: / focuses search
    document.addEventListener('keydown', e => {
        if (e.key === '/' && document.activeElement.tagName !== 'INPUT'
                          && document.activeElement.tagName !== 'TEXTAREA'
                          && document.activeElement.tagName !== 'SELECT') {
            e.preventDefault();
            byId('search-input').focus();
        }
    });

    checkHealth();
    loadProducts();
});

// ── Mode cards ───────────────────────────────────────────────────────────────
function buildModeCards() {
    const row = byId('mode-cards-row');
    MODES.forEach(m => {
        const col = document.createElement('div');
        col.className = 'col-6 col-sm-4 col-lg-2';
        col.innerHTML = `
            <div class="mode-card${m.id === activeMode ? ' active' : ''}" data-mode="${m.id}">
                <span class="mode-card-pattern">${escHtml(m.pattern)}</span>
                <div class="mode-card-name">${escHtml(m.name)}</div>
                <div class="mode-card-desc">${escHtml(m.desc)}</div>
            </div>`;
        col.querySelector('.mode-card').addEventListener('click', () => setMode(m.id));
        row.appendChild(col);
    });
    renderHint(activeMode);
}

function setMode(id) {
    activeMode = id;
    document.querySelectorAll('.mode-card')
        .forEach(c => c.classList.toggle('active', c.dataset.mode === id));
    renderHint(id);
}

function renderHint(id) {
    const m = MODES.find(x => x.id === id);
    const bar = byId('mode-hint');
    if (!m) { bar.innerHTML = ''; return; }
    const pills = m.examples.map(e =>
        `<button class="eg-pill" onclick="loadExample('${escHtml(e)}')">${escHtml(e)}</button>`
    ).join('');
    bar.innerHTML = `
        <i class="bi bi-info-circle hint-icon"></i>
        <div class="hint-content">
            ${m.hint}<br>
            <span style="color:#7a96b8;font-size:0.78rem">${m.when}</span>
            <div class="hint-examples">
                <span class="eg-label">Try:</span>${pills}
            </div>
        </div>`;
}

function loadExample(val) {
    byId('search-input').value = val;
    byId('search-input').focus();
}

// ── Enum filter tabs ──────────────────────────────────────────────────────────
function buildEnumFilterTabs() {
    const container = byId('enum-filter-tabs');
    if (!container) return;
    container.innerHTML = '';

    Object.entries(ENUM_FILTERS).forEach(([field, meta]) => {
        const wrapper = document.createElement('div');
        wrapper.className = 'enum-filter-group';

        const heading = document.createElement('div');
        heading.className = 'enum-filter-label';
        heading.innerHTML = `<i class="bi bi-tag me-1"></i>${escHtml(meta.label)}`;
        wrapper.appendChild(heading);

        const pills = document.createElement('div');
        pills.className = 'enum-pills d-flex flex-wrap gap-1';

        meta.values.forEach(val => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'enum-pill';
            btn.dataset.field = field;
            btn.dataset.value = val;
            btn.textContent = val;
            btn.addEventListener('click', () => toggleEnumFilter(field, val, btn));
            pills.appendChild(btn);
        });

        wrapper.appendChild(pills);
        container.appendChild(wrapper);
    });
}

function toggleEnumFilter(field, val, btn) {
    const set = activeEnumFilters[field];
    if (set.has(val)) {
        set.delete(val);
        btn.classList.remove('active');
    } else {
        set.add(val);
        btn.classList.add('active');
    }
}

// ── Health check ─────────────────────────────────────────────────────────────
// BUG FIX: 404 from /actuator/health means actuator is not installed, but the
// server IS running. Treat 404 as online, not degraded.
async function checkHealth() {
    const el = byId('nav-status');
    try {
        const res = await fetch('/actuator/health', { signal: AbortSignal.timeout(4000) });
        if (res.ok) {
            el.innerHTML = '<span class="status-dot online"></span><span class="text-white-50 small">API Online</span>';
        } else if (res.status === 404) {
            // Actuator not installed — but we reached the server fine
            el.innerHTML = '<span class="status-dot online"></span><span class="text-white-50 small">API Online</span>';
        } else {
            el.innerHTML = '<span class="status-dot warn"></span><span class="text-white-50 small">API Degraded</span>';
        }
    } catch {
        el.innerHTML = '<span class="status-dot offline"></span><span class="text-white-50 small">API Offline</span>';
    }
}

// ── Products ─────────────────────────────────────────────────────────────────
async function loadProducts() {
    try {
        const products = await apiFetch(`${API}/products`);
        byId('product-count').textContent = products.length;
        renderProducts(products);
    } catch (err) {
        byId('product-list').innerHTML =
            `<div class="alert alert-danger m-2 py-1 small">Could not load products: ${escHtml(err.message)}</div>`;
    }
}

function renderProducts(products) {
    const el = byId('product-list');
    if (!products.length) {
        el.innerHTML = '<p class="empty-state text-center">No products found</p>';
        return;
    }
    el.innerHTML = products.map(p =>
        `<a href="#" class="list-group-item list-group-item-action product-item" data-id="${p.productId}">
             <i class="bi bi-box me-2 text-primary"></i>${escHtml(p.name)}
         </a>`
    ).join('');
    el.querySelectorAll('.product-item').forEach(item =>
        item.addEventListener('click', e => {
            e.preventDefault();
            el.querySelectorAll('.product-item').forEach(x => x.classList.remove('active'));
            item.classList.add('active');
            selectedProductId = item.dataset.id;
            clearVersions(); clearEcTable();
            loadVersions(selectedProductId);
        })
    );
}

// ── Versions ─────────────────────────────────────────────────────────────────
async function loadVersions(productId) {
    const c = byId('versions-container');
    c.innerHTML = spinnerHtml();
    try {
        const versions = await apiFetch(`${API}/versions/product/${productId}`);
        byId('version-count').textContent = versions.length;
        renderVersions(versions);
    } catch (err) {
        c.innerHTML =
            `<div class="alert alert-danger m-2 py-1 small">Could not load versions: ${escHtml(err.message)}</div>`;
    }
}

function renderVersions(versions) {
    const c = byId('versions-container');
    if (!versions.length) {
        c.innerHTML = '<p class="empty-state text-center">No versions found</p>';
        return;
    }
    c.innerHTML = '<div class="list-group">' + versions.map(v =>
        `<a href="#" class="list-group-item list-group-item-action version-item" data-id="${v.versionId}">
             <i class="bi bi-tag me-2 text-secondary"></i>${escHtml(v.versionNumber)}
         </a>`
    ).join('') + '</div>';
    c.querySelectorAll('.version-item').forEach(item =>
        item.addEventListener('click', e => {
            e.preventDefault();
            c.querySelectorAll('.version-item').forEach(x => x.classList.remove('active'));
            item.classList.add('active');
            selectedVersionId = item.dataset.id;
            loadErrorCodes(selectedVersionId);
        })
    );
}

// ── Error codes table ─────────────────────────────────────────────────────────
async function loadErrorCodes(versionId) {
    const info = byId('ec-info');
    info.innerHTML = spinnerHtml('sm');
    byId('ec-table').innerHTML =
        '<tr><td colspan="8" class="text-center text-muted py-3">Loading…</td></tr>';
    try {
        allErrorCodes  = await apiFetch(`${API}/errorCodes/byVersionId/${versionId}`);
        filteredCodes  = [...allErrorCodes];
        ecPage         = 1;
        byId('ec-count-badge').textContent = allErrorCodes.length;
        info.innerHTML = allErrorCodes.length
            ? `<div class="alert alert-info py-1 px-3 small m-2 mb-0">
                   <i class="bi bi-info-circle me-1"></i>
                   ${allErrorCodes.length} error codes — click any row for full details.
               </div>`
            : '<p class="empty-state text-center small">No error codes for this version.</p>';
        renderEcTable();
    } catch (err) {
        info.innerHTML = `<div class="alert alert-danger m-2 py-1 small">Failed to load: ${escHtml(err.message)}</div>`;
        byId('ec-table').innerHTML = '<tr><td colspan="8" class="text-center text-danger">Failed to load error codes</td></tr>';
    }
}

function renderEcTable(codes) {
    if (codes !== undefined) filteredCodes = codes;
    const tbody     = byId('ec-table');
    const total     = filteredCodes.length;
    const pages     = Math.ceil(total / EC_PAGE_SIZE) || 1;
    if (ecPage > pages) ecPage = pages;

    byId('ec-prev-btn').disabled = ecPage === 1;
    byId('ec-next-btn').disabled = ecPage === pages;

    const start  = (ecPage - 1) * EC_PAGE_SIZE;
    const end    = Math.min(start + EC_PAGE_SIZE, total);
    const info   = total ? `Showing ${start + 1}–${end} of ${total}` : '—';
    byId('ec-page-info').textContent        = info;
    byId('ec-page-info-bottom').textContent = info;

    if (!total) {
        tbody.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-3">No error codes matched</td></tr>';
        return;
    }
    tbody.innerHTML = filteredCodes.slice(start, end).map((ec, i) => `
        <tr class="ec-row" data-ecid="${escHtml(ec.errorCodeId)}">
            <td class="text-muted">${start + i + 1}</td>
            <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
            <td><small>${escHtml(ec.conditionId) || '—'}</small></td>
            <td><small>${escHtml(ec.component) || '—'}</small></td>
            <td>${sevBadge(ec.severity)}</td>
            <td>${chBadge(ec.callhome)}</td>
            <td>${escHtml(ec.alertName) || '—'}</td>
            <td class="text-muted"><small>${escHtml(truncate(ec.description, 60)) || '—'}</small></td>
        </tr>`).join('');
    tbody.querySelectorAll('.ec-row').forEach(row =>
        row.addEventListener('click', () => openDetail(row.dataset.ecid)));
}

function filterEcTable() {
    const q = byId('ec-filter-input').value.trim().toLowerCase();
    ecPage  = 1;
    filteredCodes = q
        ? allErrorCodes.filter(ec =>
            ['errorCodeId','conditionId','eventCode','component','severity',
             'alertName','description','internalDescription','rca','internalRca']
                .some(f => ec[f]?.toLowerCase().includes(q)))
        : [...allErrorCodes];
    renderEcTable();
}

// ── Search ───────────────────────────────────────────────────────────────────
async function runSearch() {
    const q     = byId('search-input').value.trim();
    const mode  = activeMode;
    const field = byId('field-select').value;

    // Build enum filter params
    const enumParams = {};
    Object.entries(activeEnumFilters).forEach(([f, set]) => {
        if (set.size > 0) enumParams[f] = [...set].join(',');
    });

    if (!q && Object.keys(enumParams).length === 0) {
        showToast('info', 'Enter a search term or select at least one filter.');
        return;
    }

    const card  = byId('results-card');
    const body  = byId('results-body');
    const badge = byId('results-badge');

    card.classList.remove('d-none');
    body.innerHTML = `<div class="text-center py-4">${spinnerHtml('sm')} Searching…</div>`;
    badge.textContent = '';

    // When no text query, use WILDCARD mode with '*' so backend returns all records
    // (only enum filters apply). When user has typed a query, use their chosen mode.
    const effectiveQ    = q || '*';
    const effectiveMode = q ? (mode !== 'CONTAINS' ? mode : null) : 'WILDCARD';
    const qs = buildQS({ q: effectiveQ, mode: effectiveMode, type: 'errorCode', field, ...enumParams });

    try {
        const res  = await fetch(`${API}/search?${qs}`);
        const data = await res.json();

        if (!res.ok) {
            const msg = (typeof data?.message === 'string') ? data.message : `Error ${res.status}`;
            body.innerHTML = `
                <div class="p-3">
                    <div class="alert alert-warning d-flex gap-2 mb-0">
                        <i class="bi bi-exclamation-triangle-fill mt-1" style="flex-shrink:0"></i>
                        <div><strong>Search error:</strong> ${escHtml(msg)}</div>
                    </div>
                </div>`;
            return;
        }

        renderResults(data, q, mode);
    } catch (err) {
        body.innerHTML =
            `<div class="p-3"><div class="alert alert-danger">Search failed: ${escHtml(err.message)}</div></div>`;
    }
}

function renderResults(data, q, mode) {
    const body  = byId('results-body');
    const badge = byId('results-badge');
    const bd    = data.breakdown || {};
    const total = bd.total || 0;

    badge.textContent = total;

    if (total === 0) {
        body.innerHTML = `
            <div class="text-center text-muted py-5">
                <i class="bi bi-emoji-neutral d-block mb-2" style="font-size:2rem;opacity:.3"></i>
                No results matched — try a different term or mode
            </div>`;
        return;
    }

    const EC_FIELDS = [
        'errorCodeId','conditionId','eventCode',
        'component','severity','callhome','eventSource','alertType',
        'obsoleteEvent','defaultEvent','resendTimeout','thresholdCount','thresholdInterval',
        'alertName','description','internalDescription','formatString','arguments',
        'rca','internalRca','correctiveAction','internalRemedy'
    ];

    let html = `
        <div class="results-summary">
            <span class="results-total">${total} result${total !== 1 ? 's' : ''} found</span>
            <span class="breakdown-chip">${bd.errorCodes || 0} error codes</span>
            <span class="breakdown-chip">${bd.products || 0} products</span>
            <span class="breakdown-chip">${bd.versions || 0} versions</span>
            ${data.limitApplied ? '<span class="limit-warning"><i class="bi bi-exclamation-circle me-1"></i>Results capped — narrow your query or add a field filter</span>' : ''}
        </div>`;

    if (data.errorCodes?.length) {
        html += `
            <div class="entity-header">
                <i class="bi bi-exclamation-circle text-danger"></i>
                Error codes
                <span class="entity-count">${data.errorCodes.length}</span>
            </div>
            <div class="table-responsive table-container">
                <table class="table table-hover table-sm mb-0">
                    <thead class="table-light">
                        <tr>
                            <th class="sticky-th" style="width:40px">#</th>
                            <th class="sticky-th">Code ID</th>
                            <th class="sticky-th">Severity</th>
                            <th class="sticky-th">Source</th>
                            <th class="sticky-th">Alert name</th>
                            <th class="sticky-th">Matched value</th>
                            <th class="sticky-th">Field</th>
                        </tr>
                    </thead>
                    <tbody>
                    ${data.errorCodes.map((ec, i) => {
                        const mf = findMatchField(ec, q, mode, EC_FIELDS);
                        const mv = mf ? hlText(ec[mf], q, mode) : '—';
                        return `<tr class="ec-row" data-ecid="${escHtml(ec.errorCodeId)}">
                            <td class="text-muted">${i + 1}</td>
                            <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
                            <td>${sevBadge(ec.severity)}</td>
                            <td><small>${escHtml(ec.eventSource) || '—'}</small></td>
                            <td><small>${escHtml(ec.alertName) || '—'}</small></td>
                            <td style="max-width:260px"><small>${mv}</small></td>
                            <td>${mf ? `<span class="matched-tag">${escHtml(mf)}</span>` : ''}</td>
                        </tr>`;
                    }).join('')}
                    </tbody>
                </table>
            </div>`;
    }

    if (data.products?.length) {
        html += `
            <div class="entity-header">
                <i class="bi bi-box text-primary"></i>
                Products
                <span class="entity-count">${data.products.length}</span>
            </div>
            <table class="table table-hover table-sm mb-0">
                <thead class="table-light">
                    <tr><th style="width:40px">#</th><th>ID</th><th>Name</th><th>Field</th></tr>
                </thead>
                <tbody>
                ${data.products.map((p, i) => `
                    <tr>
                        <td class="text-muted">${i + 1}</td>
                        <td><span class="badge bg-secondary">${p.productId}</span></td>
                        <td>${hlText(p.name, q, mode)}</td>
                        <td><span class="matched-tag">name</span></td>
                    </tr>`).join('')}
                </tbody>
            </table>`;
    }

    if (data.versions?.length) {
        html += `
            <div class="entity-header">
                <i class="bi bi-layers text-warning"></i>
                Versions
                <span class="entity-count">${data.versions.length}</span>
            </div>
            <table class="table table-hover table-sm mb-0">
                <thead class="table-light">
                    <tr><th style="width:40px">#</th><th>ID</th><th>Version number</th><th>Product</th><th>Field</th></tr>
                </thead>
                <tbody>
                ${data.versions.map((v, i) => `
                    <tr>
                        <td class="text-muted">${i + 1}</td>
                        <td><span class="badge bg-secondary">${v.versionId}</span></td>
                        <td>${hlText(v.versionNumber, q, mode)}</td>
                        <td><small class="text-muted">${escHtml(v.product?.name || '—')}</small></td>
                        <td><span class="matched-tag">versionNumber</span></td>
                    </tr>`).join('')}
                </tbody>
            </table>`;
    }

    body.innerHTML = html;
    body.querySelectorAll('.ec-row').forEach(row =>
        row.addEventListener('click', () => openDetail(row.dataset.ecid)));
}

function clearSearch() {
    byId('search-input').value = '';
    byId('field-select').value = '';
    byId('results-card').classList.add('d-none');
    byId('results-body').innerHTML = '';
    byId('results-badge').textContent = '';
    // Reset enum filters
    Object.values(activeEnumFilters).forEach(set => set.clear());
    document.querySelectorAll('.enum-pill.active').forEach(b => b.classList.remove('active'));
}

// ── Quick ID lookup ───────────────────────────────────────────────────────────
async function runQuickLookup() {
    const query = byId('qid-input').value.trim();
    if (!query) { showToast('info', 'Enter an ID to look up.'); return; }

    const results = byId('qid-results');
    results.innerHTML = `<div class="text-muted small py-1">${spinnerHtml('sm')} Looking up…</div>`;

    try {
        const found = [];

        // Try numeric internal ID first
        const num = parseInt(query, 10);
        if (!isNaN(num)) {
            try {
                const res = await fetch(`${API}/errorCodes/${num}`);
                if (res.ok) {
                    const ec = await res.json();
                    if (ec?.id === num) found.push(ec);
                }
            } catch (_) {}
        }

        // Search by errorCodeId substring across all records
        const all    = await apiFetch(`${API}/errorCodes`);
        const lowerQ = query.toLowerCase();
        all.forEach(ec => {
            const matchNum   = String(ec.id) === query;
            const matchEcId  = ec.errorCodeId?.toLowerCase().includes(lowerQ);
            if ((matchNum || matchEcId) && !found.find(x => x.id === ec.id)) {
                found.push(ec);
            }
        });

        if (!found.length) {
            results.innerHTML =
                `<p class="text-muted small mb-0">No records found for "<strong>${escHtml(query)}</strong>"</p>`;
            return;
        }

        results.innerHTML = `
            <div class="table-responsive" style="max-height:240px;border-radius:6px">
                <table class="table table-hover table-sm table-bordered mb-0 bg-white">
                    <thead class="table-dark">
                        <tr><th>#</th><th>Int. ID</th><th>Code ID</th><th>Component</th><th>Severity</th><th>Alert name</th></tr>
                    </thead>
                    <tbody>
                    ${found.map((ec, i) => `
                        <tr class="ec-row" data-ecid="${escHtml(ec.errorCodeId)}" style="cursor:pointer">
                            <td class="text-muted">${i + 1}</td>
                            <td><span class="badge bg-secondary">${ec.id ?? '—'}</span></td>
                            <td><code class="text-primary">${escHtml(ec.errorCodeId) || '—'}</code></td>
                            <td><small>${escHtml(ec.component) || '—'}</small></td>
                            <td>${sevBadge(ec.severity)}</td>
                            <td>${escHtml(ec.alertName) || '—'}</td>
                        </tr>`).join('')}
                    </tbody>
                </table>
            </div>`;
        results.querySelectorAll('.ec-row').forEach(row =>
            row.addEventListener('click', () => openDetail(row.dataset.ecid)));
    } catch (err) {
        results.innerHTML = `<p class="text-danger small mb-0">Lookup failed: ${escHtml(err.message)}</p>`;
    }
}

function clearQuickLookup() {
    byId('qid-input').value = '';
    byId('qid-results').innerHTML = '';
}

// ── Detail modal ─────────────────────────────────────────────────────────────
async function openDetail(errorCodeId) {
    const content = byId('ec-detail-content');
    content.innerHTML = spinnerHtml();
    ecModal.show();
    try {
        const data = await apiFetch(`${API}/errorCodes/findByErrorCodeId/${encodeURIComponent(errorCodeId)}`);
        const ec   = Array.isArray(data) ? data[0] : data;
        if (!ec) throw new Error('No data returned');
        content.innerHTML = `
            <table class="table table-bordered detail-table mb-0">
                <tbody>
                ${[
                    ['Internal ID',                  `<span class="badge bg-secondary">${ec.id ?? '—'}</span>`],
                    ['Error Code ID',                `<code class="text-primary fs-6">${escHtml(ec.errorCodeId)}</code>`],
                    ['Condition ID',                 escHtml(ec.conditionId)],
                    ['Event Code',                   escHtml(ec.eventCode)],
                    ['Component',                    escHtml(ec.component)],
                    ['Severity',                     sevBadge(ec.severity)],
                    ['Event Source',                 escHtml(ec.eventSource)],
                    ['Alert Type',                   escHtml(ec.alertType)],
                    ['Call Home',                    chBadge(ec.callhome)],
                    ['Obsolete Event',               escHtml(ec.obsoleteEvent)],
                    ['Default Event',                escHtml(ec.defaultEvent)],
                    ['Resend Timeout',               escHtml(ec.resendTimeout)],
                    ['Threshold Count',              escHtml(ec.thresholdCount)],
                    ['Threshold Interval',           escHtml(ec.thresholdInterval)],
                    ['Alert Name',                   `<strong>${escHtml(ec.alertName)}</strong>`],
                    ['Description (customer)',       escHtml(ec.description)],
                    ['Description (internal)',       escHtml(ec.internalDescription)],
                    ['Arguments',                    `<code>${escHtml(ec.arguments)}</code>`],
                    ['Format String',                `<code>${escHtml(ec.formatString)}</code>`],
                    ['Root Cause (customer)',        escHtml(ec.rca)],
                    ['Root Cause (internal)',        escHtml(ec.internalRca)],
                    ['Corrective Action (customer)', escHtml(ec.correctiveAction)],
                    ['Corrective Action (internal)', escHtml(ec.internalRemedy)],
                ].map(([k, v]) => `
                    <tr>
                        <th>${k}</th>
                        <td>${v || '<span class="text-muted">N/A</span>'}</td>
                    </tr>`).join('')}
                </tbody>
            </table>`;
    } catch (err) {
        content.innerHTML =
            `<div class="alert alert-danger">Could not load details: ${escHtml(err.message)}</div>`;
    }
}

// ── Clear helpers ────────────────────────────────────────────────────────────
function clearVersions() {
    byId('versions-container').innerHTML =
        '<p class="text-muted text-center py-3 mb-0"><i class="bi bi-arrow-left-circle me-1"></i>Select a product</p>';
    byId('version-count').textContent = '—';
}

function clearEcTable() {
    allErrorCodes = filteredCodes = [];
    ecPage = 1;
    byId('ec-info').innerHTML  = '';
    byId('ec-table').innerHTML =
        '<tr><td colspan="8" class="text-center text-muted py-4"><i class="bi bi-arrow-up-circle d-block mb-1" style="font-size:1.4rem;opacity:.3"></i>Select a version above to browse error codes</td></tr>';
    byId('ec-count-badge').textContent    = '';
    byId('ec-page-info').textContent      = '—';
    byId('ec-page-info-bottom').textContent = '—';
    byId('ec-prev-btn').disabled = true;
    byId('ec-next-btn').disabled = true;
}

// ── Matching & highlighting ───────────────────────────────────────────────────
function findMatchField(obj, q, mode, fields) {
    return fields.find(f => obj[f] != null && doesMatch(String(obj[f]), q, mode));
}

// FIX: Wildcard now correctly escapes regex special characters in the literal
// parts of the pattern. e.g. v7.0* previously treated "." as regex "any char"
// — it now correctly matches literal dot.
function doesMatch(val, q, mode) {
    const vl = val.toLowerCase();
    const ql = q.toLowerCase();
    switch (mode) {
        case 'CONTAINS':    return vl.includes(ql);
        case 'STARTS_WITH': return vl.startsWith(ql);
        case 'ENDS_WITH':   return vl.endsWith(ql);
        case 'EXACT':       return vl === ql;
        case 'WILDCARD': {
            // Build a regex: escape regex metacharacters in literal chars,
            // convert * → .* and ? → .
            let rStr = '^';
            for (const c of ql) {
                if      (c === '*') rStr += '.*';
                else if (c === '?') rStr += '.';
                else rStr += c.replace(/[\\^$.|+()[\]{}]/g, '\\$&');
            }
            rStr += '$';
            try { return new RegExp(rStr).test(vl); }
            catch (_) { return false; }
        }
        case 'REGEX': {
            try { return new RegExp(q).test(val); }
            catch (_) { return false; }
        }
        default: return false;
    }
}

// FIX: REGEX mode now finds match positions in the ORIGINAL text first, then
// escapes each piece separately — avoiding broken HTML entities in highlights.
function hlText(text, q, mode) {
    if (text == null) return '';
    const t = String(text);

    if (mode === 'REGEX') {
        try {
            const rx = new RegExp('(' + q + ')', 'g');
            let result = '', last = 0, m;
            while ((m = rx.exec(t)) !== null) {
                result += escHtml(t.slice(last, m.index));
                result += '<mark>' + escHtml(m[0]) + '</mark>';
                last = m.index + m[0].length;
                if (m[0].length === 0) { last++; if (last > t.length) break; }
            }
            return result + escHtml(t.slice(last));
        } catch (_) { return escHtml(t); }
    }

    const ql = q.toLowerCase();
    // For WILDCARD highlighting, strip wildcards and highlight the literal part
    let needle = ql;
    if (mode === 'WILDCARD') needle = ql.replace(/[*?]/g, '');
    if (!needle) return escHtml(t);

    const parts = [];
    let rem = t, low = t.toLowerCase();
    for (;;) {
        const i = low.indexOf(needle);
        if (i < 0) { parts.push(escHtml(rem)); break; }
        parts.push(
            escHtml(rem.slice(0, i)) +
            '<mark>' + escHtml(rem.slice(i, i + needle.length)) + '</mark>'
        );
        rem = rem.slice(i + needle.length);
        low = low.slice(i + needle.length);
    }
    return parts.join('');
}

// ── Utilities ────────────────────────────────────────────────────────────────
function byId(id) { return document.getElementById(id); }
function on(id, evt, fn) { byId(id)?.addEventListener(evt, fn); }

function buildQS(params) {
    return Object.entries(params)
        .filter(([, v]) => v != null && v !== '')
        .map(([k, v]) => `${k}=${encodeURIComponent(v)}`)
        .join('&');
}

async function apiFetch(url) {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
}

function escHtml(s) {
    if (s == null) return '';
    return String(s)
        .replace(/&/g, '&amp;').replace(/</g, '&lt;')
        .replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#039;');
}

function sevBadge(s) {
    const sl  = (s || '').toLowerCase();
    const cls = { critical: 'sev-critical', error: 'sev-error',
                  warning: 'sev-warning', info: 'sev-info' }[sl] || 'sev-unknown';
    return `<span class="badge ${cls}">${escHtml(s) || 'N/A'}</span>`;
}

function chBadge(v) {
    return (v || '').toUpperCase() === 'YES'
        ? '<span class="ch-yes">YES</span>'
        : '<span class="ch-no">NO</span>';
}

function truncate(t, max) {
    if (!t) return '';
    return t.length > max ? t.slice(0, max) + '…' : t;
}

function spinnerHtml(size = '') {
    const cls = size === 'sm' ? 'spinner-border-sm' : '';
    return `<div class="text-center py-2">
        <div class="spinner-border ${cls} text-primary" role="status">
            <span class="visually-hidden">Loading…</span>
        </div>
    </div>`;
}

function showToast(type, msg) {
    const c  = byId('toast-container');
    const id = `t-${Date.now()}`;
    const icons = { success: 'bi-check-circle-fill', danger: 'bi-exclamation-triangle-fill', info: 'bi-info-circle-fill' };
    c.insertAdjacentHTML('beforeend', `
        <div id="${id}" class="toast align-items-center text-bg-${type} border-0" role="alert">
            <div class="d-flex">
                <div class="toast-body">
                    <i class="bi ${icons[type] || 'bi-bell-fill'} me-2"></i>${escHtml(msg)}
                </div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast"></button>
            </div>
        </div>`);
    const el    = byId(id);
    const toast = new bootstrap.Toast(el, { delay: 4000 });
    toast.show();
    el.addEventListener('hidden.bs.toast', () => el.remove());
}
