const state = {
  username: null,
  tables: [],
  currentTable: null,
  meta: null,
  page: 1,
  limit: 20,
  search: '',
  sort: '',
  order: 'desc',
  editingRow: null,
  dialogMode: 'edit',
  initialFormValues: {},
};

const $ = (id) => document.getElementById(id);

async function api(path, options = {}) {
  const res = await fetch(`/api/admin${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      'X-Admin-Request': '1',
      ...(options.headers || {}),
    },
    credentials: 'same-origin',
  });

  const payload = await res.json().catch(() => ({ success: false, message: 'Phản hồi không hợp lệ' }));
  if (res.status === 401 && path !== '/auth/login') {
    showLogin('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.');
    throw new Error(payload.message);
  }
  if (!res.ok || !payload.success) {
    throw new Error(payload.message || `Lỗi ${res.status}`);
  }
  return payload.data;
}

function showStatus(message, isError = false) {
  const el = $('status-msg');
  el.textContent = message;
  el.className = isError ? 'error' : 'status';
  el.classList.remove('hidden');
  clearTimeout(showStatus._timer);
  showStatus._timer = setTimeout(() => el.classList.add('hidden'), 4000);
}

function showLogin(errorText = '') {
  $('app-view').classList.add('hidden');
  $('login-view').classList.remove('hidden');
  const errEl = $('login-error');
  if (errorText) {
    errEl.textContent = errorText;
    errEl.classList.remove('hidden');
  } else {
    errEl.classList.add('hidden');
  }
}

function showApp(username) {
  state.username = username;
  $('admin-user').textContent = username;
  $('login-view').classList.add('hidden');
  $('app-view').classList.remove('hidden');
}

function parseEnumValues(columnType) {
  const match = /^enum\((.+)\)$/i.exec(String(columnType || ''));
  if (!match) return null;
  const values = [];
  const regex = /'((?:[^'\\]|\\.|'')*)'/g;
  let m;
  while ((m = regex.exec(match[1])) !== null) {
    values.push(m[1].replace(/''/g, "'"));
  }
  return values.length > 0 ? values : null;
}

async function loadTables(selectFirst = false) {
  const data = await api('/tables');
  state.tables = data.tables;
  renderSidebar();
  if (selectFirst && state.tables.length > 0) {
    await selectTable(state.tables[0].name);
  }
}

function renderSidebar() {
  const nav = $('table-nav');
  nav.textContent = '';
  for (const t of state.tables) {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `nav-item${state.currentTable === t.name ? ' active' : ''}`;

    const nameSpan = document.createElement('span');
    nameSpan.textContent = t.name;

    const countSpan = document.createElement('span');
    countSpan.className = 'nav-count';
    countSpan.textContent = t.readOnly ? `${t.rowCount} (RO)` : String(t.rowCount);

    btn.append(nameSpan, countSpan);
    btn.addEventListener('click', () => selectTable(t.name));
    nav.appendChild(btn);
  }
}

async function selectTable(tableName) {
  state.currentTable = tableName;
  state.page = 1;
  state.search = '';
  state.sort = '';
  state.order = 'desc';
  $('search-input').value = '';
  renderSidebar();
  await loadRows();
}

async function loadRows() {
  if (!state.currentTable) return;
  const params = new URLSearchParams({
    page: String(state.page),
    limit: String(state.limit),
  });
  if (state.search) params.set('q', state.search);
  if (state.sort) {
    params.set('sort', state.sort);
    params.set('order', state.order);
  }

  const data = await api(`/tables/${encodeURIComponent(state.currentTable)}?${params.toString()}`);
  state.meta = data.meta;
  renderTable(data.meta, data.rows, data.pagination);
}

function renderTable(meta, rows, pagination) {
  $('table-title').textContent = meta.table;

  const badge = $('table-badge');
  if (meta.readOnly) {
    badge.textContent = 'Chỉ xem';
    badge.classList.remove('hidden');
  } else if (!meta.primaryKey) {
    badge.textContent = 'Không có khóa chính đơn';
    badge.classList.remove('hidden');
  } else {
    badge.classList.add('hidden');
  }

  $('create-btn').classList.toggle('hidden', !meta.canCreate);

  const thead = $('data-table').querySelector('thead');
  const tbody = $('data-table').querySelector('tbody');
  thead.textContent = '';
  tbody.textContent = '';

  const canModify = !meta.readOnly && Boolean(meta.primaryKey);
  const headRow = document.createElement('tr');
  for (const col of meta.columns) {
    const th = document.createElement('th');
    const arrow = state.sort === col.name ? (state.order === 'asc' ? ' ▲' : ' ▼') : '';
    th.textContent = `${col.name}${arrow}`;
    th.title = `${col.columnType}${col.nullable ? ' (NULL)' : ''}`;
    th.addEventListener('click', () => {
      if (state.sort === col.name) {
        state.order = state.order === 'asc' ? 'desc' : 'asc';
      } else {
        state.sort = col.name;
        state.order = 'asc';
      }
      loadRows().catch((err) => showStatus(err.message, true));
    });
    headRow.appendChild(th);
  }
  if (canModify) {
    const thAct = document.createElement('th');
    thAct.textContent = 'Thao tác';
    headRow.appendChild(thAct);
  }
  thead.appendChild(headRow);

  if (rows.length === 0) {
    const tr = document.createElement('tr');
    const td = document.createElement('td');
    td.colSpan = meta.columns.length + (canModify ? 1 : 0);
    td.className = 'muted';
    td.textContent = 'Không có dữ liệu.';
    tr.appendChild(td);
    tbody.appendChild(tr);
  } else {
    for (const row of rows) {
      const tr = document.createElement('tr');
      for (const col of meta.columns) {
        const td = document.createElement('td');
        const val = row[col.name];
        if (val === null) {
          td.textContent = 'NULL';
          td.className = 'null-val';
        } else {
          const text = String(val);
          td.textContent = text;
          td.title = text;
        }
        tr.appendChild(td);
      }

      if (canModify) {
        const tdAct = document.createElement('td');
        tdAct.className = 'actions-cell';

        const editBtn = document.createElement('button');
        editBtn.type = 'button';
        editBtn.className = 'btn btn-sm';
        editBtn.textContent = 'Sửa';
        editBtn.addEventListener('click', () => openDialog('edit', row));

        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'btn btn-sm btn-danger';
        delBtn.textContent = 'Xóa';
        delBtn.addEventListener('click', () => handleDelete(row));

        tdAct.append(editBtn, delBtn);
        tr.appendChild(tdAct);
      }
      tbody.appendChild(tr);
    }
  }

  $('page-info').textContent = `Trang ${pagination.page} / ${pagination.totalPages} (${pagination.total} bản ghi)`;
  $('prev-btn').disabled = pagination.page <= 1;
  $('next-btn').disabled = pagination.page >= pagination.totalPages;
}

function openDialog(mode, row = null) {
  state.dialogMode = mode;
  state.editingRow = row;
  state.initialFormValues = {};

  $('dialog-title').textContent =
    mode === 'create'
      ? `Thêm mới vào ${state.meta.table}`
      : `Sửa ${state.meta.table} #${row[state.meta.primaryKey]}`;
  $('dialog-error').classList.add('hidden');

  const container = $('dialog-fields');
  container.textContent = '';

  const fields = state.meta.columns.filter((c) =>
    mode === 'create' ? c.creatable : c.editable && !c.isPrimary
  );

  for (const col of fields) {
    const wrap = document.createElement('div');
    wrap.className = 'field';

    const label = document.createElement('label');
    label.htmlFor = `field-${col.name}`;
    label.textContent = col.name;

    const hint = document.createElement('small');
    hint.textContent = `${col.columnType}${col.nullable ? ' · để trống = NULL' : ' · bắt buộc'}`;

    let input;
    const enumVals = parseEnumValues(col.columnType);
    if (enumVals) {
      input = document.createElement('select');
      if (col.nullable) {
        const opt = document.createElement('option');
        opt.value = '';
        opt.textContent = '(NULL)';
        input.appendChild(opt);
      }
      for (const v of enumVals) {
        const opt = document.createElement('option');
        opt.value = v;
        opt.textContent = v;
        input.appendChild(opt);
      }
    } else if (['text', 'tinytext', 'mediumtext', 'longtext', 'json'].includes(col.dataType)) {
      input = document.createElement('textarea');
    } else {
      input = document.createElement('input');
      if (['tinyint', 'smallint', 'mediumint', 'int', 'bigint', 'decimal', 'float', 'double'].includes(col.dataType)) {
        input.type = 'number';
        input.step = ['decimal', 'float', 'double'].includes(col.dataType) ? 'any' : '1';
      } else {
        input.type = 'text';
      }
    }

    input.id = `field-${col.name}`;
    input.name = col.name;
    const rawVal = mode === 'edit' && row[col.name] !== null ? String(row[col.name]) : '';
    input.value = rawVal;
    state.initialFormValues[col.name] = rawVal;

    wrap.append(label, input, hint);
    container.appendChild(wrap);
  }

  $('row-dialog').showModal();
}

async function handleDelete(row) {
  const pk = state.meta.primaryKey;
  const id = row[pk];
  if (!window.confirm(`Xóa bản ghi ${state.meta.table} (${pk} = ${id})?`)) return;
  try {
    await api(`/tables/${encodeURIComponent(state.meta.table)}/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    });
    showStatus(`Đã xóa bản ghi ${id}.`);
    await loadTables(false);
    await loadRows();
  } catch (err) {
    showStatus(err.message, true);
  }
}

$('login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  $('login-error').classList.add('hidden');
  try {
    const data = await api('/auth/login', {
      method: 'POST',
      body: JSON.stringify({
        username: $('login-username').value,
        password: $('login-password').value,
      }),
    });
    $('login-password').value = '';
    showApp(data.username);
    await loadTables(true);
  } catch (err) {
    const errEl = $('login-error');
    errEl.textContent = err.message;
    errEl.classList.remove('hidden');
  }
});

$('logout-btn').addEventListener('click', async () => {
  await api('/auth/logout', { method: 'POST' }).catch(() => {});
  showLogin();
});

$('search-form').addEventListener('submit', (e) => {
  e.preventDefault();
  state.search = $('search-input').value.trim();
  state.page = 1;
  loadRows().catch((err) => showStatus(err.message, true));
});

$('refresh-btn').addEventListener('click', () => {
  loadTables(false).then(() => loadRows()).catch((err) => showStatus(err.message, true));
});

$('create-btn').addEventListener('click', () => openDialog('create'));
$('prev-btn').addEventListener('click', () => {
  state.page -= 1;
  loadRows().catch((err) => showStatus(err.message, true));
});
$('next-btn').addEventListener('click', () => {
  state.page += 1;
  loadRows().catch((err) => showStatus(err.message, true));
});

$('dialog-close').addEventListener('click', () => $('row-dialog').close());
$('dialog-cancel').addEventListener('click', () => $('row-dialog').close());

$('row-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const errEl = $('dialog-error');
  errEl.classList.add('hidden');

  const form = e.currentTarget;
  const payload = {};
  for (const el of form.querySelectorAll('[name]')) {
    if (state.dialogMode === 'create') {
      if (el.value !== '') payload[el.name] = el.value;
    } else if (el.value !== state.initialFormValues[el.name]) {
      payload[el.name] = el.value;
    }
  }

  if (Object.keys(payload).length === 0) {
    errEl.textContent = 'Bạn chưa nhập hoặc thay đổi trường nào.';
    errEl.classList.remove('hidden');
    return;
  }

  try {
    if (state.dialogMode === 'create') {
      await api(`/tables/${encodeURIComponent(state.meta.table)}`, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
      showStatus('Đã thêm bản ghi mới.');
    } else {
      const id = state.editingRow[state.meta.primaryKey];
      await api(`/tables/${encodeURIComponent(state.meta.table)}/${encodeURIComponent(id)}`, {
        method: 'PATCH',
        body: JSON.stringify(payload),
      });
      showStatus(`Đã cập nhật bản ghi ${id}.`);
    }
    $('row-dialog').close();
    await loadTables(false);
    await loadRows();
  } catch (err) {
    errEl.textContent = err.message;
    errEl.classList.remove('hidden');
  }
});

(async function bootstrap() {
  try {
    const me = await api('/auth/me');
    showApp(me.username);
    await loadTables(true);
  } catch {
    showLogin();
  }
})();