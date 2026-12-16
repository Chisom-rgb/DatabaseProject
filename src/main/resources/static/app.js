const api = '/api';
const statusDiv = document.getElementById('status');
const tableSelect = document.getElementById('table-select');
const tableView = document.getElementById('table-view');
const formView = document.getElementById('form-view');
const controlsDiv = document.getElementById('table-controls');
const analyticsButtons = document.getElementById('analytics-buttons');
const analyticsResult = document.getElementById('analytics-result');
const schemas = {};
let currentTable;

// ── Tab switching ─────────────────────────────────────────────────────────────
document.querySelectorAll('.tab-btn').forEach(btn => {
    btn.addEventListener('click', () => {
        document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
        document.querySelectorAll('.tab-panel').forEach(p => p.style.display = 'none');
        btn.classList.add('active');
        document.getElementById('tab-' + btn.dataset.tab).style.display = 'block';
        statusDiv.textContent = '';
        if (btn.dataset.tab === 'analytics') loadAnalyticsButtons();
    });
});

// ── Analytics ─────────────────────────────────────────────────────────────────
const ANALYTICS_LABELS = {
    'customer-vehicle-history': '👤 Customer & Vehicle History',
    'invoice-summary':          '🧾 Service Invoice Summary',
    'open-appointments':        '📅 Open / In-Progress Appointments',
    'package-popularity':       '📦 Maintenance Package Popularity',
    'parts-usage':              '🔩 Parts Usage & Stock',
    'revenue-by-vehicle-type':  '🚙 Revenue by Vehicle Type',
    'top-salespeople':          '🏆 Top Salespeople by Revenue',
};

async function loadAnalyticsButtons() {
    if (analyticsButtons.children.length) return; // already loaded
    try {
        const queries = await request(`${api}/analytics`);
        queries.forEach(({ name }) => {
            const btn = document.createElement('button');
            btn.className = 'analytics-btn';
            btn.textContent = ANALYTICS_LABELS[name] || name;
            btn.addEventListener('click', () => runAnalytics(name, btn));
            analyticsButtons.appendChild(btn);
        });
    } catch (error) {
        setStatus(`Could not load analytics: ${error.message}`, true);
    }
}

async function runAnalytics(name, activeBtn) {
    document.querySelectorAll('.analytics-btn').forEach(b => b.classList.remove('running'));
    activeBtn.classList.add('running');
    setStatus(`Running: ${ANALYTICS_LABELS[name] || name}…`);
    analyticsResult.replaceChildren();
    try {
        const rows = await request(`${api}/analytics/${encodeURIComponent(name)}`);
        if (!rows.length) {
            analyticsResult.textContent = 'No results found.';
            setStatus('Query returned no rows.');
            return;
        }
        const heading = document.createElement('h3');
        heading.textContent = ANALYTICS_LABELS[name] || name;
        analyticsResult.appendChild(heading);
        const table = document.createElement('table');
        const head = table.createTHead().insertRow();
        Object.keys(rows[0]).forEach(col => {
            const th = document.createElement('th');
            th.textContent = col;
            head.appendChild(th);
        });
        const body = table.createTBody();
        rows.forEach(row => {
            const tr = body.insertRow();
            Object.values(row).forEach(val => {
                tr.insertCell().textContent = val ?? '';
            });
        });
        analyticsResult.appendChild(table);
        setStatus(`${rows.length} row${rows.length === 1 ? '' : 's'} returned.`);
    } catch (error) {
        setStatus(`Query failed: ${error.message}`, true);
    } finally {
        activeBtn.classList.remove('running');
    }
}

function setStatus(message, isError = false) {
    statusDiv.textContent = message;
    statusDiv.style.color = isError ? '#b00' : '#176b48';
}

async function request(url, options = {}) {
    const response = await fetch(url, options);
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
        throw new Error(payload.message || payload.error || `Request failed (${response.status})`);
    }
    return payload;
}

async function fetchTables() {
    try {
        const tables = await request(`${api}/tables`);
        tableSelect.replaceChildren(...tables.map(table => {
            const option = document.createElement('option');
            option.value = table.name;
            option.textContent = table.name;
            return option;
        }));
        if (tables.length) {
            currentTable = tables[0].name;
            await loadTable(currentTable);
        }
    } catch (error) {
        setStatus(`Could not load tables: ${error.message}. Check that MySQL is running and the schema is loaded.`, true);
    }
}

async function loadTable(table) {
    currentTable = table;
    tableSelect.value = table;
    formView.replaceChildren();
    setStatus(`Loading ${table}...`);
    try {
        schemas[table] = await request(`${api}/tables/${encodeURIComponent(table)}/schema`);
        await fetchRows(table);
    } catch (error) {
        setStatus(`Could not load ${table}: ${error.message}`, true);
    }
}

tableSelect.addEventListener('change', () => {
    const val = tableSelect.value;
    if (val) loadTable(val);
});
document.getElementById('refresh-btn').addEventListener('click', () => {
    if (currentTable) fetchRows(currentTable);
});

async function fetchRows(table, search = '') {
    if (!table || table === 'undefined') {
        setStatus('Please select a table first.', true);
        return;
    }
    setStatus('Loading records...');
    try {
        const rows = await request(`${api}/tables/${encodeURIComponent(table)}/rows?search=${encodeURIComponent(search)}`);
        renderTable(table, rows);
        renderControls(table, search);
        setStatus(`Showing ${rows.length} record${rows.length === 1 ? '' : 's'}.`);
    } catch (error) {
        setStatus(`Could not load records: ${error.message}`, true);
    }
}

function renderControls(table, search = '') {
    controlsDiv.replaceChildren();
    const searchLabel = document.createElement('label');
    searchLabel.textContent = 'Search text fields: ';
    const searchInput = document.createElement('input');
    searchInput.type = 'search';
    searchInput.placeholder = 'Enter a name, VIN, status, etc.';
    searchInput.value = search;
    searchInput.addEventListener('keydown', event => {
        if (event.key === 'Enter') fetchRows(table, searchInput.value);
    });
    searchLabel.appendChild(searchInput);
    controlsDiv.appendChild(searchLabel);

    const searchButton = document.createElement('button');
    searchButton.textContent = 'Search';
    searchButton.addEventListener('click', () => fetchRows(table, searchInput.value));
    controlsDiv.appendChild(searchButton);

    const addButton = document.createElement('button');
    addButton.textContent = 'Add new record';
    addButton.addEventListener('click', () => renderForm(table, {}, true));
    controlsDiv.appendChild(addButton);
}

function renderTable(table, rows) {
    const schema = schemas[table];
    tableView.replaceChildren();
    if (!rows.length) {
        tableView.textContent = 'No records found. Use Add new record to create one.';
        return;
    }

    const tableElement = document.createElement('table');
    const head = tableElement.createTHead().insertRow();
    schema.columns.forEach(column => {
        const cell = document.createElement('th');
        cell.textContent = column.name + (column.foreignTable ? ' (related)' : '');
        head.appendChild(cell);
    });
    const actionHeader = document.createElement('th');
    actionHeader.textContent = 'Actions';
    head.appendChild(actionHeader);

    const body = tableElement.createTBody();
    rows.forEach(row => {
        const tr = body.insertRow();
        schema.columns.forEach(column => {
            tr.insertCell().textContent = row[column.name] ?? '';
        });
        const actions = tr.insertCell();
        const editButton = document.createElement('button');
        editButton.textContent = 'Edit';
        editButton.addEventListener('click', () => renderForm(table, row, false));
        actions.appendChild(editButton);
        const deleteButton = document.createElement('button');
        deleteButton.textContent = 'Delete';
        deleteButton.addEventListener('click', () => deleteRecord(table, row));
        actions.appendChild(deleteButton);
    });
    tableView.appendChild(tableElement);
}

function inputType(column) {
    const type = column.typeName.toUpperCase();
    if (type === 'DATE') return 'date';
    if (type.includes('DATETIME') || type.includes('TIMESTAMP')) return 'datetime-local';
    if (type === 'TIME') return 'time';
    if (/INT|DECIMAL|NUMERIC|FLOAT|DOUBLE/.test(type)) return 'number';
    return 'text';
}

function inputValue(column, value) {
    if (value == null) return '';
    const type = column.typeName.toUpperCase();
    if (type.includes('DATETIME') || type.includes('TIMESTAMP')) return String(value).replace(' ', 'T').slice(0, 16);
    return String(value);
}

async function renderForm(table, row, isCreate) {
    const schema = schemas[table];
    formView.replaceChildren();
    const heading = document.createElement('h2');
    heading.textContent = isCreate ? `Add ${table} record` : `Edit ${table} record`;
    formView.appendChild(heading);
    const form = document.createElement('form');

    for (const column of schema.columns) {
        if (column.generated || (column.autoIncrement && isCreate)) continue;
        const field = document.createElement('div');
        field.className = 'form-row';
        const label = document.createElement('label');
        label.textContent = `${column.name}${column.primaryKey ? ' (key)' : ''}${column.foreignTable ? ` (links to ${column.foreignTable})` : ''}`;
        field.appendChild(label);

        let input;
        if (column.foreignTable) {
            input = document.createElement('select');
            if (column.nullable) {
                const none = document.createElement('option');
                none.value = '';
                none.textContent = 'None';
                input.appendChild(none);
            }
            try {
                const relatedRows = await request(`${api}/tables/${encodeURIComponent(column.foreignTable)}/rows?limit=1000`);
                relatedRows.forEach(related => {
                    const option = document.createElement('option');
                    option.value = related[column.foreignColumn];
                    option.textContent = Object.values(related).filter(value => value != null).join(' | ');
                    option.selected = String(row[column.name] ?? '') === String(option.value);
                    input.appendChild(option);
                });
            } catch (error) {
                setStatus(`Could not load ${column.foreignTable} choices: ${error.message}`, true);
            }
        } else if (column.typeName.toUpperCase().includes('TEXT')) {
            input = document.createElement('textarea');
            input.value = inputValue(column, row[column.name]);
        } else {
            input = document.createElement('input');
            input.type = inputType(column);
            input.value = inputValue(column, row[column.name]);
            if (input.type === 'number') input.step = column.decimalDigits > 0 ? 'any' : '1';
        }

        input.name = column.name;
        input.disabled = column.primaryKey && !isCreate;
        input.required = !column.nullable;
        if (column.defaultValue != null && isCreate) input.placeholder = `Default: ${column.defaultValue}`;
        field.appendChild(input);
        form.appendChild(field);
    }

    const saveButton = document.createElement('button');
    saveButton.type = 'submit';
    saveButton.textContent = isCreate ? 'Create record' : 'Save changes';
    form.appendChild(saveButton);
    const cancelButton = document.createElement('button');
    cancelButton.type = 'button';
    cancelButton.textContent = 'Cancel';
    cancelButton.addEventListener('click', () => formView.replaceChildren());
    form.appendChild(cancelButton);

    form.addEventListener('submit', async event => {
        event.preventDefault();
        const values = {};
        schema.columns.forEach(column => {
            if (column.generated || column.autoIncrement || (!isCreate && column.primaryKey)) return;
            const input = form.elements.namedItem(column.name);
            if (!input) return;
            const value = input.value;
            values[column.name] = value === '' ? null : value;
        });
        const options = {
            method: isCreate ? 'POST' : 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(values)
        };
        let url = `${api}/tables/${encodeURIComponent(table)}/rows`;
        if (!isCreate) {
            const key = Object.fromEntries(schema.primaryKey.map(name => [name, row[name]]));
            url += `?key=${encodeURIComponent(JSON.stringify(key))}`;
        }
        try {
            await request(url, options);
            setStatus(isCreate ? 'Record created.' : 'Changes saved.');
            formView.replaceChildren();
            await fetchRows(table);
        } catch (error) {
            setStatus(`Could not save record: ${error.message}`, true);
        }
    });
    formView.appendChild(form);
}

async function deleteRecord(table, row) {
    if (!window.confirm(`Delete this ${table} record? Related records may prevent deletion.`)) return;
    const schema = schemas[table];
    const key = Object.fromEntries(schema.primaryKey.map(name => [name, row[name]]));
    const url = `${api}/tables/${encodeURIComponent(table)}/rows?key=${encodeURIComponent(JSON.stringify(key))}`;
    try {
        await request(url, { method: 'DELETE' });
        setStatus('Record deleted.');
        await fetchRows(table);
    } catch (error) {
        setStatus(`Could not delete record: ${error.message}`, true);
    }
}

fetchTables();
