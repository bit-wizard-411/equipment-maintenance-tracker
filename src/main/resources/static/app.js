'use strict';

/* ------------------------------------------------------------------ */
/* State & helpers                                                     */
/* ------------------------------------------------------------------ */

const EQUIPMENT_STATUSES = ['OPERATIONAL', 'UNDER_MAINTENANCE', 'OUT_OF_SERVICE', 'RETIRED'];
const RECORD_STATUSES = ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];
const RECORD_TYPES = ['PREVENTIVE', 'CORRECTIVE', 'INSPECTION', 'CALIBRATION'];
const FREQUENCIES = ['DAILY', 'WEEKLY', 'MONTHLY', 'QUARTERLY', 'SEMI_ANNUALLY', 'ANNUALLY'];

const state = {
    token: localStorage.getItem('mt.token'),
    user: safeParse(localStorage.getItem('mt.user')),
    view: 'dashboard',
    equipment: [],
    technicians: [],
    records: [],
    schedules: [],
    equipSearch: '',
    equipStatus: '',
    recordStatus: '',
    recordEquipment: '',
};

function safeParse(value) {
    try {
        return value ? JSON.parse(value) : null;
    } catch {
        return null;
    }
}

const $ = (selector, root = document) => root.querySelector(selector);

function esc(value) {
    return String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    }[char]));
}

function pretty(value) {
    if (value === null || value === undefined || value === '') return '—';
    return String(value).toLowerCase().split('_')
        .map(word => word.charAt(0).toUpperCase() + word.slice(1))
        .join(' ');
}

function fmtDate(value) {
    if (!value) return '—';
    const date = new Date(`${value}T00:00:00`);
    if (Number.isNaN(date.getTime())) return esc(value);
    return date.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

function money(value) {
    if (value === null || value === undefined || value === '') return '—';
    return new Intl.NumberFormat(undefined, { style: 'currency', currency: 'USD' }).format(value);
}

function todayIso() {
    const now = new Date();
    const offset = now.getTimezoneOffset() * 60000;
    return new Date(now.getTime() - offset).toISOString().slice(0, 10);
}

function isAdmin() {
    return state.user && state.user.role === 'ADMIN';
}

function isOverdue(dateString) {
    return Boolean(dateString) && dateString < todayIso();
}

function statusBadge(status) {
    if (!status) return '<span class="badge">—</span>';
    const cls = status.toLowerCase().replace(/_/g, '-');
    return `<span class="badge badge-${cls}">${esc(pretty(status))}</span>`;
}

function optionsHtml(values, selected, blankLabel) {
    const blank = blankLabel ? `<option value="">${esc(blankLabel)}</option>` : '';
    const options = values.map(value =>
        `<option value="${esc(value)}" ${String(value) === String(selected) ? 'selected' : ''}>${esc(pretty(value))}</option>`
    ).join('');
    return blank + options;
}

let toastTimer;
function toast(message, isError = false) {
    const el = $('#toast');
    el.textContent = message;
    el.className = 'toast' + (isError ? ' error' : '');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add('hidden'), 3500);
}

/* ------------------------------------------------------------------ */
/* API                                                                 */
/* ------------------------------------------------------------------ */

async function api(path, { method = 'GET', body } = {}) {
    const headers = {};
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (state.token) headers.Authorization = `Bearer ${state.token}`;

    const response = await fetch(`/api${path}`, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body)
    });

    if (response.status === 401 && state.token) {
        logout();
        throw new Error('Your session expired. Please sign in again.');
    }
    if (response.status === 204) return null;

    const data = await response.json().catch(() => null);
    if (!response.ok) {
        let message = data && data.message ? data.message : `Request failed (${response.status})`;
        if (data && data.fieldErrors) {
            message += ' — ' + Object.entries(data.fieldErrors)
                .map(([field, error]) => `${field}: ${error}`)
                .join(', ');
        }
        throw new Error(message);
    }
    return data;
}

/* ------------------------------------------------------------------ */
/* Session                                                             */
/* ------------------------------------------------------------------ */

async function handleLogin(event) {
    event.preventDefault();
    const errorEl = $('#login-error');
    errorEl.classList.add('hidden');

    const username = $('#login-username').value.trim();
    const password = $('#login-password').value;
    const button = event.target.querySelector('button[type=submit]');
    button.disabled = true;
    button.textContent = 'Signing in…';

    try {
        const auth = await api('/auth/login', { method: 'POST', body: { username, password } });
        state.token = auth.token;
        state.user = { username: auth.username, role: auth.role };
        localStorage.setItem('mt.token', auth.token);
        localStorage.setItem('mt.user', JSON.stringify(state.user));

        await loadAll();
        showApp();
        await render();
    } catch (error) {
        errorEl.textContent = error.message;
        errorEl.classList.remove('hidden');
    } finally {
        button.disabled = false;
        button.textContent = 'Sign in';
    }
}

function logout() {
    state.token = null;
    state.user = null;
    state.equipment = [];
    state.technicians = [];
    state.records = [];
    state.schedules = [];
    localStorage.removeItem('mt.token');
    localStorage.removeItem('mt.user');
    closeModal();
    closeCopilot();
    showLogin();
}

function showApp() {
    $('#login-view').classList.add('hidden');
    $('#app-view').classList.remove('hidden');
    $('#user-label').textContent = state.user
        ? `${state.user.username} · ${pretty(state.user.role)}`
        : '';
    document.querySelectorAll('#tabs button').forEach(button =>
        button.classList.toggle('active', button.dataset.view === state.view));
    document.querySelectorAll('[data-admin-only]').forEach(element =>
        element.classList.toggle('hidden', !isAdmin()));
    $('#manual-form').classList.toggle('hidden', !isAdmin());
    $('#manual-note').classList.toggle('hidden', isAdmin());
    populateCopilotEquipment();
}

function showLogin() {
    $('#app-view').classList.add('hidden');
    $('#login-view').classList.remove('hidden');
    $('#login-form').reset();
    $('#login-error').classList.add('hidden');
    setTimeout(() => $('#login-username').focus(), 0);
}

/* ------------------------------------------------------------------ */
/* Data loading & routing                                              */
/* ------------------------------------------------------------------ */

async function loadAll() {
    const [equipment, technicians, records, schedules] = await Promise.all([
        api('/equipment?size=100&sort=name'),
        api('/technicians?size=100&sort=lastName'),
        api('/maintenance-records?size=100&sort=scheduledDate,desc'),
        api('/maintenance-schedules?size=100&sort=nextDueDate'),
    ]);
    state.equipment = equipment.content;
    state.technicians = technicians.content;
    state.records = records.content;
    state.schedules = schedules.content;
}

async function refresh() {
    await loadAll();
    await render();
}

function setView(view) {
    state.view = view;
    document.querySelectorAll('#tabs button').forEach(button =>
        button.classList.toggle('active', button.dataset.view === view));
    render();
}

async function render() {
    const main = $('#main');
    main.innerHTML = '<div class="loading">Loading…</div>';
    try {
        switch (state.view) {
            case 'equipment':
                renderEquipment(main);
                break;
            case 'technicians':
                renderTechnicians(main);
                break;
            case 'records':
                renderRecords(main);
                break;
            case 'schedules':
                renderSchedules(main);
                break;
            default:
                await renderDashboard(main);
        }
    } catch (error) {
        main.innerHTML = `<div class="empty">${esc(error.message)}</div>`;
    }
}

/* ------------------------------------------------------------------ */
/* Dashboard                                                           */
/* ------------------------------------------------------------------ */

function statCard(label, value, hint, tone = 'accent') {
    return `<div class="stat-card ${tone}">
        <div class="label">${esc(label)}</div>
        <div class="value">${esc(value)}</div>
        ${hint ? `<div class="hint">${esc(hint)}</div>` : ''}
    </div>`;
}

async function renderDashboard(main) {
    const due = await api('/maintenance-schedules/due?withinDays=30');
    const open = state.records.filter(record =>
        record.status === 'SCHEDULED' || record.status === 'IN_PROGRESS');
    const overdue = due.filter(schedule => isOverdue(schedule.nextDueDate));
    const recent = state.records.slice(0, 5);

    main.innerHTML = `
        <div class="page-head">
            <div><h1>Dashboard</h1><p>Overview of equipment health and upcoming maintenance.</p></div>
        </div>
        <div class="stat-grid">
            ${statCard('Equipment', state.equipment.length, 'Tracked assets')}
            ${statCard('Technicians', state.technicians.length, 'Registered staff')}
            ${statCard('Open work orders', open.length, 'Scheduled or in progress')}
            ${statCard('Due / overdue (30d)', due.length, `${overdue.length} overdue`, overdue.length ? 'danger' : 'warn')}
        </div>
        <div class="two-col">
            <section class="panel">
                <div class="panel-head"><h2>Upcoming maintenance</h2><span class="muted">${due.length} within 30 days</span></div>
                <div class="panel-body">${dueList(due)}</div>
            </section>
            <section class="panel">
                <div class="panel-head"><h2>Recent work orders</h2><button class="ghost small" onclick="setView('records')">View all</button></div>
                <div class="table-wrap">${recent.length ? recentTable(recent) : '<div class="empty">No work orders yet.</div>'}</div>
            </section>
        </div>`;
}

function dueList(due) {
    if (!due.length) return '<div class="empty">Nothing due in the next 30 days. 🎉</div>';
    return `<div class="list">${due.slice(0, 8).map(schedule => {
        const overdue = isOverdue(schedule.nextDueDate);
        return `<div class="list-row">
            <div>
                <div class="name">${esc(schedule.equipmentName || 'Equipment')}</div>
                <div class="meta">${esc(pretty(schedule.frequency))} · next ${esc(fmtDate(schedule.nextDueDate))}</div>
            </div>
            <span class="badge ${overdue ? 'badge-overdue' : 'badge-due-soon'}">${overdue ? 'Overdue' : 'Due soon'}</span>
        </div>`;
    }).join('')}</div>`;
}

function recentTable(records) {
    return `<table>
        <thead><tr><th>Equipment</th><th>Type</th><th>Status</th><th>Scheduled</th></tr></thead>
        <tbody>${records.map(record => `<tr>
            <td>${esc(record.equipmentName || '—')}</td>
            <td>${esc(pretty(record.type))}</td>
            <td>${statusBadge(record.status)}</td>
            <td>${esc(fmtDate(record.scheduledDate))}</td>
        </tr>`).join('')}</tbody>
    </table>`;
}

/* ------------------------------------------------------------------ */
/* Equipment                                                           */
/* ------------------------------------------------------------------ */

function renderEquipment(main) {
    main.innerHTML = `
        <div class="page-head">
            <div><h1>Equipment</h1><p>${state.equipment.length} assets tracked</p></div>
            ${isAdmin() ? '<button class="primary" onclick="openEquipmentForm()">+ Add equipment</button>' : ''}
        </div>
        <section class="panel">
            <div class="panel-head">
                <div class="filters">
                    <label class="field grow"><span>Search</span><input id="equip-search" placeholder="Name, serial, location…" value="${esc(state.equipSearch)}"></label>
                    <label class="field"><span>Status</span><select id="equip-status">${optionsHtml(EQUIPMENT_STATUSES, state.equipStatus, 'All statuses')}</select></label>
                </div>
            </div>
            <div class="table-wrap">
                <table>
                    <thead><tr><th>Name</th><th>Category</th><th>Serial #</th><th>Location</th><th>Status</th><th></th></tr></thead>
                    <tbody id="equip-rows"></tbody>
                </table>
            </div>
        </section>`;

    const paint = () => { $('#equip-rows').innerHTML = equipmentRows(); };
    paint();
    $('#equip-search').addEventListener('input', event => {
        state.equipSearch = event.target.value;
        paint();
    });
    $('#equip-status').addEventListener('change', event => {
        state.equipStatus = event.target.value;
        paint();
    });
}

function equipmentRows() {
    const term = state.equipSearch.trim().toLowerCase();
    const rows = state.equipment.filter(item =>
        (!state.equipStatus || item.status === state.equipStatus) &&
        (!term || [item.name, item.category, item.serialNumber, item.location, item.manufacturer, item.model]
            .some(value => String(value || '').toLowerCase().includes(term))));

    if (!rows.length) {
        return '<tr><td colspan="6"><div class="empty">No equipment matches your filters.</div></td></tr>';
    }

    return rows.map(item => `
        <tr>
            <td>
                <span class="cell-strong">${esc(item.name)}</span>
                <span class="cell-sub">${esc([item.manufacturer, item.model].filter(Boolean).join(' ') || '—')}</span>
            </td>
            <td>${esc(item.category || '—')}</td>
            <td>${esc(item.serialNumber)}</td>
            <td>${esc(item.location || '—')}</td>
            <td>${statusBadge(item.status)}</td>
            <td><div class="actions">
                ${isAdmin()
                    ? `<button class="icon-btn" onclick="openEquipmentForm(${item.id})">Edit</button>
                       <button class="icon-btn danger" onclick="deleteEquipment(${item.id})">Delete</button>`
                    : ''}
            </div></td>
        </tr>`).join('');
}

function openEquipmentForm(id) {
    const item = id ? state.equipment.find(entry => entry.id === id) : null;
    const values = item || { status: 'OPERATIONAL', purchaseDate: todayIso() };
    openModal(item ? 'Edit equipment' : 'Add equipment', [
        { name: 'name', label: 'Name', type: 'text', required: true },
        { name: 'category', label: 'Category', type: 'text' },
        { name: 'serialNumber', label: 'Serial number', type: 'text', required: true },
        { name: 'manufacturer', label: 'Manufacturer', type: 'text' },
        { name: 'model', label: 'Model', type: 'text' },
        { name: 'location', label: 'Location', type: 'text' },
        { name: 'purchaseDate', label: 'Purchase date', type: 'date' },
        { name: 'status', label: 'Status', type: 'select', options: EQUIPMENT_STATUSES },
        { name: 'notes', label: 'Notes', type: 'textarea' },
    ], values, async data => {
        if (id) await api(`/equipment/${id}`, { method: 'PUT', body: data });
        else await api('/equipment', { method: 'POST', body: data });
        await refresh();
        toast(id ? 'Equipment updated' : 'Equipment created');
    });
}

async function deleteEquipment(id) {
    const item = state.equipment.find(entry => entry.id === id);
    if (!confirm(`Delete "${item ? item.name : 'this item'}"? This cannot be undone.`)) return;
    try {
        await api(`/equipment/${id}`, { method: 'DELETE' });
        await refresh();
        toast('Equipment deleted');
    } catch (error) {
        toast(error.message, true);
    }
}

/* ------------------------------------------------------------------ */
/* Technicians                                                         */
/* ------------------------------------------------------------------ */

function renderTechnicians(main) {
    main.innerHTML = `
        <div class="page-head">
            <div><h1>Technicians</h1><p>${state.technicians.length} registered</p></div>
            ${isAdmin() ? '<button class="primary" onclick="openTechnicianForm()">+ Add technician</button>' : ''}
        </div>
        <section class="panel">
            <div class="table-wrap">
                <table>
                    <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Status</th><th></th></tr></thead>
                    <tbody>${technicianRows()}</tbody>
                </table>
            </div>
        </section>`;
}

function technicianRows() {
    if (!state.technicians.length) {
        return '<tr><td colspan="5"><div class="empty">No technicians yet.</div></td></tr>';
    }
    return state.technicians.map(item => `
        <tr>
            <td>
                <span class="cell-strong">${esc(item.firstName)} ${esc(item.lastName)}</span>
                <span class="cell-sub">${esc(item.specialty || 'General')}</span>
            </td>
            <td>${esc(item.email)}</td>
            <td>${esc(item.phone || '—')}</td>
            <td>${item.active
                ? '<span class="badge badge-operational">Active</span>'
                : '<span class="badge badge-inactive">Inactive</span>'}</td>
            <td><div class="actions">
                ${isAdmin()
                    ? `<button class="icon-btn" onclick="openTechnicianForm(${item.id})">Edit</button>
                       <button class="icon-btn danger" onclick="deleteTechnician(${item.id})">Delete</button>`
                    : ''}
            </div></td>
        </tr>`).join('');
}

function openTechnicianForm(id) {
    const item = id ? state.technicians.find(entry => entry.id === id) : null;
    const values = item || { active: true };
    openModal(item ? 'Edit technician' : 'Add technician', [
        { name: 'firstName', label: 'First name', type: 'text', required: true },
        { name: 'lastName', label: 'Last name', type: 'text', required: true },
        { name: 'email', label: 'Email', type: 'email', required: true },
        { name: 'phone', label: 'Phone', type: 'text' },
        { name: 'specialty', label: 'Specialty', type: 'text' },
        { name: 'active', label: 'Active', type: 'checkbox' },
    ], values, async data => {
        if (id) await api(`/technicians/${id}`, { method: 'PUT', body: data });
        else await api('/technicians', { method: 'POST', body: data });
        await refresh();
        toast(id ? 'Technician updated' : 'Technician created');
    });
}

async function deleteTechnician(id) {
    const item = state.technicians.find(entry => entry.id === id);
    if (!confirm(`Delete "${item ? item.firstName + ' ' + item.lastName : 'this technician'}"?`)) return;
    try {
        await api(`/technicians/${id}`, { method: 'DELETE' });
        await refresh();
        toast('Technician deleted');
    } catch (error) {
        toast(error.message, true);
    }
}

/* ------------------------------------------------------------------ */
/* Work orders                                                         */
/* ------------------------------------------------------------------ */

function renderRecords(main) {
    main.innerHTML = `
        <div class="page-head">
            <div><h1>Work Orders</h1><p>${state.records.length} maintenance records</p></div>
            <button class="primary" onclick="openRecordForm()">+ New work order</button>
        </div>
        <section class="panel">
            <div class="panel-head">
                <div class="filters">
                    <label class="field"><span>Status</span><select id="rec-status">${optionsHtml(RECORD_STATUSES, state.recordStatus, 'All statuses')}</select></label>
                    <label class="field"><span>Equipment</span><select id="rec-equipment">${equipmentFilterOptions()}</select></label>
                </div>
            </div>
            <div class="table-wrap">
                <table>
                    <thead><tr><th>Equipment</th><th>Technician</th><th>Type</th><th>Status</th><th>Scheduled</th><th>Cost</th><th></th></tr></thead>
                    <tbody id="rec-rows"></tbody>
                </table>
            </div>
        </section>`;

    const paint = () => { $('#rec-rows').innerHTML = recordRows(); };
    paint();
    $('#rec-status').addEventListener('change', event => {
        state.recordStatus = event.target.value;
        paint();
    });
    $('#rec-equipment').addEventListener('change', event => {
        state.recordEquipment = event.target.value;
        paint();
    });
}

function equipmentFilterOptions() {
    const options = state.equipment.map(item =>
        `<option value="${item.id}" ${String(item.id) === String(state.recordEquipment) ? 'selected' : ''}>${esc(item.name)}</option>`
    ).join('');
    return `<option value="">All equipment</option>${options}`;
}

function recordRows() {
    const rows = state.records.filter(record =>
        (!state.recordStatus || record.status === state.recordStatus) &&
        (!state.recordEquipment || String(record.equipmentId) === String(state.recordEquipment)));

    if (!rows.length) {
        return '<tr><td colspan="7"><div class="empty">No work orders match your filters.</div></td></tr>';
    }

    return rows.map(record => `
        <tr>
            <td>
                <span class="cell-strong">${esc(record.equipmentName || '—')}</span>
                <span class="cell-sub">${esc(record.description || '')}</span>
            </td>
            <td>${esc(record.technicianName || 'Unassigned')}</td>
            <td>${esc(pretty(record.type))}</td>
            <td>${statusBadge(record.status)}</td>
            <td>${esc(fmtDate(record.scheduledDate))}</td>
            <td>${esc(money(record.cost))}</td>
            <td><div class="actions">
                <button class="icon-btn" onclick="openRecordForm(${record.id})">Edit</button>
                ${isAdmin() ? `<button class="icon-btn danger" onclick="deleteRecord(${record.id})">Delete</button>` : ''}
            </div></td>
        </tr>`).join('');
}

function openRecordForm(id) {
    if (!state.equipment.length) {
        toast('Add equipment before creating a work order.', true);
        return;
    }
    const item = id ? state.records.find(entry => entry.id === id) : null;
    const values = item || {
        type: 'PREVENTIVE',
        status: 'SCHEDULED',
        scheduledDate: todayIso(),
        equipmentId: state.equipment[0].id,
    };
    openModal(item ? 'Edit work order' : 'New work order', [
        {
            name: 'equipmentId', label: 'Equipment', type: 'select', numeric: true, required: true,
            options: state.equipment.map(entry => ({
                value: entry.id,
                label: `${entry.name} (${entry.serialNumber})`
            }))
        },
        {
            name: 'technicianId', label: 'Technician', type: 'select', numeric: true, allowBlank: true,
            options: state.technicians.map(entry => ({
                value: entry.id,
                label: `${entry.firstName} ${entry.lastName}`
            }))
        },
        { name: 'type', label: 'Type', type: 'select', options: RECORD_TYPES },
        { name: 'status', label: 'Status', type: 'select', options: RECORD_STATUSES },
        { name: 'scheduledDate', label: 'Scheduled date', type: 'date' },
        { name: 'completedDate', label: 'Completed date', type: 'date' },
        { name: 'cost', label: 'Cost', type: 'number' },
        { name: 'description', label: 'Description', type: 'textarea' },
        { name: 'workPerformed', label: 'Work performed', type: 'textarea' },
    ], values, async data => {
        if (id) await api(`/maintenance-records/${id}`, { method: 'PUT', body: data });
        else await api('/maintenance-records', { method: 'POST', body: data });
        await refresh();
        toast(id ? 'Work order updated' : 'Work order created');
    });
}

async function deleteRecord(id) {
    if (!confirm('Delete this work order?')) return;
    try {
        await api(`/maintenance-records/${id}`, { method: 'DELETE' });
        await refresh();
        toast('Work order deleted');
    } catch (error) {
        toast(error.message, true);
    }
}

/* ------------------------------------------------------------------ */
/* Schedules                                                           */
/* ------------------------------------------------------------------ */

function renderSchedules(main) {
    main.innerHTML = `
        <div class="page-head">
            <div><h1>Schedules</h1><p>Recurring preventive maintenance</p></div>
            ${isAdmin() ? '<button class="primary" onclick="openScheduleForm()">+ Add schedule</button>' : ''}
        </div>
        <section class="panel">
            <div class="table-wrap">
                <table>
                    <thead><tr><th>Equipment</th><th>Frequency</th><th>Last performed</th><th>Next due</th><th>Status</th><th></th></tr></thead>
                    <tbody>${scheduleRows()}</tbody>
                </table>
            </div>
        </section>`;
}

function scheduleRows() {
    if (!state.schedules.length) {
        return '<tr><td colspan="6"><div class="empty">No schedules yet.</div></td></tr>';
    }
    return state.schedules.map(item => {
        const overdue = item.active && isOverdue(item.nextDueDate);
        return `
        <tr>
            <td>
                <span class="cell-strong">${esc(item.equipmentName || '—')}</span>
                <span class="cell-sub">${esc(item.notes || '')}</span>
            </td>
            <td>${esc(pretty(item.frequency))}</td>
            <td>${esc(fmtDate(item.lastPerformedDate))}</td>
            <td>${overdue
                ? `<span class="badge badge-overdue">${esc(fmtDate(item.nextDueDate))}</span>`
                : esc(fmtDate(item.nextDueDate))}</td>
            <td>${item.active
                ? '<span class="badge badge-operational">Active</span>'
                : '<span class="badge badge-inactive">Inactive</span>'}</td>
            <td><div class="actions">
                ${isAdmin()
                    ? `<button class="icon-btn" onclick="openScheduleForm(${item.id})">Edit</button>
                       <button class="icon-btn danger" onclick="deleteSchedule(${item.id})">Delete</button>`
                    : ''}
            </div></td>
        </tr>`;
    }).join('');
}

function openScheduleForm(id) {
    if (!state.equipment.length) {
        toast('Add equipment before creating a schedule.', true);
        return;
    }
    const item = id ? state.schedules.find(entry => entry.id === id) : null;
    const values = item || {
        frequency: 'MONTHLY',
        nextDueDate: todayIso(),
        active: true,
        equipmentId: state.equipment[0].id,
    };
    openModal(item ? 'Edit schedule' : 'Add schedule', [
        {
            name: 'equipmentId', label: 'Equipment', type: 'select', numeric: true, required: true,
            options: state.equipment.map(entry => ({
                value: entry.id,
                label: `${entry.name} (${entry.serialNumber})`
            }))
        },
        { name: 'frequency', label: 'Frequency', type: 'select', options: FREQUENCIES },
        { name: 'lastPerformedDate', label: 'Last performed', type: 'date' },
        { name: 'nextDueDate', label: 'Next due', type: 'date', required: true },
        { name: 'active', label: 'Active', type: 'checkbox' },
        { name: 'notes', label: 'Notes', type: 'textarea' },
    ], values, async data => {
        if (id) await api(`/maintenance-schedules/${id}`, { method: 'PUT', body: data });
        else await api('/maintenance-schedules', { method: 'POST', body: data });
        await refresh();
        toast(id ? 'Schedule updated' : 'Schedule created');
    });
}

async function deleteSchedule(id) {
    if (!confirm('Delete this maintenance schedule?')) return;
    try {
        await api(`/maintenance-schedules/${id}`, { method: 'DELETE' });
        await refresh();
        toast('Schedule deleted');
    } catch (error) {
        toast(error.message, true);
    }
}

/* ------------------------------------------------------------------ */
/* Modal & form rendering                                              */
/* ------------------------------------------------------------------ */

function renderField(field, value) {
    if (field.type === 'select') {
        const options = (field.options || []).map(option => {
            const optionValue = typeof option === 'object' ? option.value : option;
            const optionLabel = typeof option === 'object' ? option.label : pretty(option);
            const selected = String(value ?? '') === String(optionValue) ? 'selected' : '';
            return `<option value="${esc(optionValue)}" ${selected}>${esc(optionLabel)}</option>`;
        }).join('');
        const blank = field.allowBlank ? '<option value="">— None —</option>' : '';
        return `<label class="field"><span>${esc(field.label)}</span>
            <select name="${field.name}" ${field.required ? 'required' : ''}>${blank}${options}</select></label>`;
    }
    if (field.type === 'textarea') {
        return `<label class="field"><span>${esc(field.label)}</span>
            <textarea name="${field.name}" rows="3">${esc(value ?? '')}</textarea></label>`;
    }
    if (field.type === 'checkbox') {
        return `<label class="field checkbox">
            <input type="checkbox" name="${field.name}" ${value ? 'checked' : ''}>
            <span>${esc(field.label)}</span></label>`;
    }
    return `<label class="field"><span>${esc(field.label)}</span>
        <input type="${field.type}" name="${field.name}" value="${esc(value ?? '')}" ${field.required ? 'required' : ''}></label>`;
}

function openModal(title, fields, values, onSubmit) {
    const root = $('#modal-root');
    root.innerHTML = `
        <div class="modal-backdrop">
            <form class="modal" id="modal-form">
                <h2>${esc(title)}</h2>
                <div class="modal-body">${fields.map(field => renderField(field, values ? values[field.name] : undefined)).join('')}</div>
                <p class="error hidden" id="modal-error"></p>
                <div class="modal-actions">
                    <button type="button" class="ghost" id="modal-cancel">Cancel</button>
                    <button type="submit" class="primary">Save</button>
                </div>
            </form>
        </div>`;

    const form = $('#modal-form');
    $('#modal-cancel').addEventListener('click', closeModal);

    form.addEventListener('submit', async event => {
        event.preventDefault();
        const errorEl = $('#modal-error');
        errorEl.classList.add('hidden');

        const data = {};
        for (const field of fields) {
            const input = form.elements[field.name];
            if (field.type === 'checkbox') data[field.name] = input.checked;
            else if (input.value === '') data[field.name] = null;
            else if (field.type === 'number' || field.numeric) data[field.name] = Number(input.value);
            else data[field.name] = input.value;
        }

        const button = form.querySelector('button[type=submit]');
        button.disabled = true;
        try {
            await onSubmit(data);
            closeModal();
        } catch (error) {
            errorEl.textContent = error.message;
            errorEl.classList.remove('hidden');
            button.disabled = false;
        }
    });

    const first = form.querySelector('input, select, textarea');
    if (first) first.focus();
}

function closeModal() {
    $('#modal-root').innerHTML = '';
}

/* ------------------------------------------------------------------ */
/* Bootstrap                                                           */
/* ------------------------------------------------------------------ */

function bindEvents() {
    $('#login-form').addEventListener('submit', handleLogin);
    $('#logout-btn').addEventListener('click', logout);
    document.querySelectorAll('#tabs button').forEach(button =>
        button.addEventListener('click', () => setView(button.dataset.view)));

    $('#copilot-btn').addEventListener('click', openCopilot);
    $('#copilot-close').addEventListener('click', closeCopilot);
    $('#copilot-backdrop').addEventListener('click', closeCopilot);
    $('#copilot-form').addEventListener('submit', handleCopilotSubmit);
    document.querySelectorAll('#copilot-tabs button').forEach(button =>
        button.addEventListener('click', () => setCopilotTab(button.dataset.copilotTab)));
    $('#copilot-suggestions').addEventListener('click', event => {
        const button = event.target.closest('button[data-prompt]');
        if (button) sendCopilotQuestion(button.dataset.prompt);
    });
    $('#manual-form').addEventListener('submit', handleManualUpload);
    $('#audit-refresh').addEventListener('click', loadAudit);
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && !$('#copilot-drawer').classList.contains('hidden')) {
            closeCopilot();
        }
    });
}

async function init() {
    bindEvents();
    if (state.token && state.user) {
        try {
            await loadAll();
            showApp();
            await render();
        } catch (error) {
            if (state.token) {
                showApp();
                $('#main').innerHTML = `<div class="empty">${esc(error.message)}</div>`;
            }
        }
    } else {
        showLogin();
    }
}

document.addEventListener('DOMContentLoaded', init);

/* ------------------------------------------------------------------ */
/* Maintenance Copilot                                                 */
/* ------------------------------------------------------------------ */

const copilot = {
    tab: 'chat',
    busy: false,
    status: null,
};

function openCopilot() {
    $('#copilot-drawer').classList.remove('hidden');
    $('#copilot-drawer').setAttribute('aria-hidden', 'false');
    $('#copilot-backdrop').classList.remove('hidden');
    populateCopilotEquipment();
    setCopilotTab(copilot.tab);
    loadCopilotStatus();
    setTimeout(() => $('#copilot-input').focus(), 50);
}

function closeCopilot() {
    $('#copilot-drawer').classList.add('hidden');
    $('#copilot-drawer').setAttribute('aria-hidden', 'true');
    $('#copilot-backdrop').classList.add('hidden');
}

function populateCopilotEquipment() {
    const select = $('#copilot-equipment');
    if (!select) return;
    const current = select.value;
    const options = ['<option value="">All equipment</option>']
        .concat(state.equipment.map(equipment =>
            `<option value="${equipment.id}">${esc(equipment.name)}</option>`));
    select.innerHTML = options.join('');
    select.value = current;
}

function setCopilotTab(tab) {
    if (tab === 'audit' && !isAdmin()) tab = 'chat';
    copilot.tab = tab;
    document.querySelectorAll('#copilot-tabs button').forEach(button =>
        button.classList.toggle('active', button.dataset.copilotTab === tab));
    const panels = { chat: '#copilot-chat', knowledge: '#copilot-knowledge', audit: '#copilot-audit' };
    Object.entries(panels).forEach(([name, selector]) =>
        $(selector).classList.toggle('hidden', name !== tab));

    if (tab === 'knowledge') loadManuals();
    if (tab === 'audit') loadAudit();
}

async function loadCopilotStatus() {
    const dot = $('#copilot-status-dot');
    const text = $('#copilot-status-text');
    dot.className = 'status-dot';
    text.textContent = 'Checking local model…';
    try {
        const status = await api('/ai/status');
        copilot.status = status;
        text.title = status.message || '';
        if (!status.enabled) {
            dot.classList.add('offline');
            text.textContent = 'Copilot disabled';
        } else if (!status.available) {
            dot.classList.add('offline');
            text.textContent = 'Ollama offline';
        } else {
            dot.classList.add('online');
            const manuals = status.manualCount === 1 ? '1 manual' : `${status.manualCount} manuals`;
            text.textContent = `${status.chatModel} · ${manuals}`;
        }
    } catch (error) {
        dot.classList.add('offline');
        text.textContent = 'Status unavailable';
        text.title = error.message;
    }
}

function handleCopilotSubmit(event) {
    event.preventDefault();
    sendCopilotQuestion($('#copilot-input').value);
}

function scrollChat() {
    const messages = $('#copilot-messages');
    messages.scrollTop = messages.scrollHeight;
}

function addChatBubble(role, text) {
    const bubble = document.createElement('div');
    bubble.className = `chat-bubble ${role}`;
    if (text !== undefined) {
        const paragraph = document.createElement('p');
        paragraph.textContent = text;
        bubble.appendChild(paragraph);
    }
    $('#copilot-messages').appendChild(bubble);
    scrollChat();
    return bubble;
}

function addTypingBubble() {
    const bubble = addChatBubble('assistant');
    bubble.innerHTML = '<span class="typing"><span></span><span></span><span></span></span>';
    return bubble;
}

function formatLatency(ms) {
    if (typeof ms !== 'number') return '';
    return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`;
}

function citationChips(citations) {
    const container = document.createElement('div');
    container.className = 'citation-chips';
    (citations || []).forEach(citation => {
        const chip = document.createElement('span');
        chip.className = 'citation-chip';
        chip.textContent = citation.page
            ? `${citation.source}, p.${citation.page}`
            : citation.source;
        chip.title = citation.snippet || '';
        container.appendChild(chip);
    });
    return container;
}

async function sendCopilotQuestion(rawQuestion) {
    const question = String(rawQuestion || '').trim();
    if (!question || copilot.busy) return;

    copilot.busy = true;
    $('#copilot-send').disabled = true;
    $('#copilot-input').value = '';

    addChatBubble('user', question);
    const typing = addTypingBubble();

    const equipmentId = $('#copilot-equipment').value || null;
    const payload = { question, equipmentId: equipmentId ? Number(equipmentId) : null };

    try {
        const answer = await api('/ai/ask', { method: 'POST', body: payload });
        typing.remove();
        renderCopilotAnswer(question, equipmentId, answer);
    } catch (error) {
        typing.remove();
        addChatBubble('assistant error-bubble', error.message);
    } finally {
        copilot.busy = false;
        $('#copilot-send').disabled = false;
        scrollChat();
    }
}

function renderCopilotAnswer(question, equipmentId, data) {
    const bubble = addChatBubble('assistant');
    const paragraph = document.createElement('p');
    paragraph.textContent = data.answer || '(The model returned an empty answer.)';
    bubble.appendChild(paragraph);

    const meta = document.createElement('div');
    meta.className = 'chat-meta';
    if (data.citations && data.citations.length) {
        meta.appendChild(citationChips(data.citations));
    } else {
        const none = document.createElement('span');
        none.className = 'muted small';
        none.textContent = 'No matching manual excerpt.';
        meta.appendChild(none);
    }
    const latency = document.createElement('span');
    latency.className = 'copilot-latency';
    latency.textContent = `${data.model || 'local model'} · ${formatLatency(data.latencyMs)}`;
    meta.appendChild(latency);
    bubble.appendChild(meta);

    const actions = document.createElement('div');
    actions.className = 'chat-actions';
    const draftButton = document.createElement('button');
    draftButton.type = 'button';
    draftButton.textContent = 'Draft work order';
    draftButton.addEventListener('click', () => requestDraft(question, equipmentId, bubble));
    actions.appendChild(draftButton);
    bubble.appendChild(actions);
    scrollChat();
}

async function requestDraft(question, equipmentId, anchorBubble) {
    if (copilot.busy) return;
    copilot.busy = true;
    const typing = addTypingBubble();
    try {
        const draft = await api('/ai/draft-work-order', {
            method: 'POST',
            body: { request: question, equipmentId: equipmentId ? Number(equipmentId) : null },
        });
        typing.remove();
        renderDraftCard(anchorBubble, draft);
    } catch (error) {
        typing.remove();
        addChatBubble('assistant error-bubble', error.message);
    } finally {
        copilot.busy = false;
        scrollChat();
    }
}

function renderDraftCard(anchorBubble, draft) {
    const card = document.createElement('div');
    card.className = 'draft-card';

    const heading = document.createElement('h4');
    heading.textContent = 'Draft work order — review before creating';
    card.appendChild(heading);

    const equipmentField = document.createElement('label');
    equipmentField.className = 'field compact';
    const equipmentLabel = document.createElement('span');
    equipmentLabel.textContent = 'Equipment';
    const equipmentSelect = document.createElement('select');
    equipmentSelect.innerHTML = ['<option value="">— Choose equipment —</option>']
        .concat(state.equipment.map(equipment =>
            `<option value="${equipment.id}">${esc(equipment.name)}</option>`))
        .join('');
    equipmentSelect.value = draft.equipmentId ? String(draft.equipmentId) : '';
    equipmentField.append(equipmentLabel, equipmentSelect);
    card.appendChild(equipmentField);

    const typeField = document.createElement('label');
    typeField.className = 'field compact';
    const typeLabel = document.createElement('span');
    typeLabel.textContent = 'Type';
    const typeSelect = document.createElement('select');
    typeSelect.innerHTML = optionsHtml(RECORD_TYPES, draft.type);
    typeField.append(typeLabel, typeSelect);
    card.appendChild(typeField);

    const dateField = document.createElement('label');
    dateField.className = 'field compact';
    const dateLabel = document.createElement('span');
    dateLabel.textContent = 'Scheduled date';
    const dateInput = document.createElement('input');
    dateInput.type = 'date';
    dateInput.value = draft.scheduledDate || todayIso();
    dateField.append(dateLabel, dateInput);
    card.appendChild(dateField);

    const descriptionField = document.createElement('label');
    descriptionField.className = 'field compact';
    const descriptionLabel = document.createElement('span');
    descriptionLabel.textContent = 'Description';
    const descriptionInput = document.createElement('textarea');
    descriptionInput.rows = 3;
    descriptionInput.maxLength = 500;
    descriptionInput.value = draft.description || '';
    descriptionField.append(descriptionLabel, descriptionInput);
    card.appendChild(descriptionField);

    const source = document.createElement('div');
    source.className = 'draft-line muted small';
    source.textContent = draft.source ? `Grounded in ${draft.source}` : 'No manual source cited';
    card.appendChild(source);

    if (draft.citations && draft.citations.length) {
        const meta = document.createElement('div');
        meta.className = 'chat-meta';
        meta.appendChild(citationChips(draft.citations));
        card.appendChild(meta);
    }

    const actions = document.createElement('div');
    actions.className = 'draft-actions';
    const createButton = document.createElement('button');
    createButton.type = 'button';
    createButton.className = 'primary small';
    createButton.textContent = 'Create work order';
    const dismissButton = document.createElement('button');
    dismissButton.type = 'button';
    dismissButton.className = 'ghost small';
    dismissButton.textContent = 'Discard';
    actions.append(createButton, dismissButton);
    card.appendChild(actions);

    dismissButton.addEventListener('click', () => card.remove());
    createButton.addEventListener('click', async () => {
        const selectedEquipment = equipmentSelect.value;
        if (!selectedEquipment) {
            toast('Choose the equipment for this work order', true);
            return;
        }
        createButton.disabled = true;
        try {
            const created = await api('/maintenance-records', {
                method: 'POST',
                body: {
                    equipmentId: Number(selectedEquipment),
                    type: typeSelect.value,
                    status: 'SCHEDULED',
                    scheduledDate: dateInput.value || todayIso(),
                    description: descriptionInput.value,
                },
            });
            card.innerHTML = '';
            const done = document.createElement('p');
            done.textContent = `Work order #${created.id} created and scheduled.`;
            card.appendChild(done);
            const view = document.createElement('button');
            view.type = 'button';
            view.className = 'ghost small';
            view.textContent = 'View work orders';
            view.addEventListener('click', () => {
                closeCopilot();
                setView('records');
            });
            card.appendChild(view);
            toast(`Work order #${created.id} created`);
            await refresh();
        } catch (error) {
            toast(error.message, true);
            createButton.disabled = false;
        }
    });

    anchorBubble.appendChild(card);
    scrollChat();
}

async function loadManuals() {
    const list = $('#manual-list');
    list.innerHTML = '<li class="muted small">Loading…</li>';
    try {
        const manuals = await api('/ai/manuals');
        $('#manual-count').textContent = manuals.length === 1 ? '1 manual' : `${manuals.length} manuals`;
        if (!manuals.length) {
            list.innerHTML = '<li class="muted small">No manuals indexed yet. Upload one, or ask a question to build the bundled SOP index.</li>';
            return;
        }
        list.innerHTML = '';
        manuals.forEach(manual => {
            const item = document.createElement('li');
            const title = document.createElement('div');
            title.className = 'manual-title';
            title.textContent = manual.title;
            const meta = document.createElement('div');
            meta.className = 'manual-meta';
            meta.textContent = `${manual.filename} · ${manual.chunkCount} sections · ${manual.uploadedBy || 'system'}`;
            item.append(title, meta);
            list.appendChild(item);
        });
    } catch (error) {
        list.innerHTML = '';
        const item = document.createElement('li');
        item.className = 'muted small';
        item.textContent = error.message;
        list.appendChild(item);
    }
}

async function handleManualUpload(event) {
    event.preventDefault();
    if (!isAdmin()) return;

    const form = event.target;
    const fileInput = form.elements.file;
    if (!fileInput.files || !fileInput.files.length) {
        toast('Choose a manual file first', true);
        return;
    }

    const formData = new FormData();
    formData.append('file', fileInput.files[0]);
    const title = form.elements.title.value.trim();
    if (title) formData.append('title', title);

    const button = form.querySelector('button[type=submit]');
    button.disabled = true;
    button.textContent = 'Embedding locally…';

    try {
        const response = await fetch('/api/ai/manuals', {
            method: 'POST',
            headers: state.token ? { Authorization: `Bearer ${state.token}` } : {},
            body: formData,
        });
        if (response.status === 401 && state.token) {
            logout();
            throw new Error('Your session expired. Please sign in again.');
        }
        const data = await response.json().catch(() => null);
        if (!response.ok) {
            throw new Error(data && data.message ? data.message : `Upload failed (${response.status})`);
        }
        toast(`Indexed ${data.chunkCount} sections from ${data.title}`);
        form.reset();
        await loadManuals();
        await loadCopilotStatus();
    } catch (error) {
        toast(error.message, true);
    } finally {
        button.disabled = false;
        button.textContent = 'Upload & index';
    }
}

async function loadAudit() {
    const list = $('#audit-list');
    list.innerHTML = '<p class="muted small">Loading…</p>';
    try {
        const page = await api('/ai/audit?size=25&sort=createdAt,desc');
        if (!page.content.length) {
            list.innerHTML = '<p class="muted small">No AI activity yet.</p>';
            return;
        }
        list.innerHTML = '';
        page.content.forEach(entry => {
            const item = document.createElement('div');
            item.className = 'audit-item';

            const head = document.createElement('div');
            head.className = 'audit-head';
            const who = document.createElement('span');
            who.textContent = `${entry.username} · ${pretty(entry.action)}`;
            const when = document.createElement('span');
            when.textContent = new Date(entry.createdAt).toLocaleString();
            head.append(who, when);

            const question = document.createElement('div');
            question.className = 'audit-question';
            question.textContent = entry.question;

            const answer = document.createElement('div');
            answer.className = 'audit-answer';
            answer.textContent = entry.answer || '';

            item.append(head, question, answer);

            const citations = document.createElement('div');
            citations.className = 'audit-citations';
            citations.textContent = `${entry.citations || 'no citations'} · ${entry.model} · ${formatLatency(entry.latencyMs)}`;
            item.appendChild(citations);
            list.appendChild(item);
        });
    } catch (error) {
        list.innerHTML = '';
        const item = document.createElement('p');
        item.className = 'muted small';
        item.textContent = error.message;
        list.appendChild(item);
    }
}
