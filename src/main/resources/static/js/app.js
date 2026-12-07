(() => {
  'use strict';

  const app = document.getElementById('app');
  const nav = document.getElementById('nav');
  const CATEGORIES = ['TECHNICAL', 'CULTURAL', 'SPORTS', 'WORKSHOP', 'SEMINAR', 'OTHER'];
  const EVENT_STATUSES = ['DRAFT', 'PENDING_APPROVAL', 'PUBLISHED', 'REJECTED', 'CANCELLED'];
  const REG_STATUSES = ['PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'];
  const STAT_LABELS = {
    upcomingEvents: 'Upcoming events', pendingRegistrations: 'Registrations pending',
    approvedRegistrations: 'Registrations approved', certificatesEarned: 'Certificates earned',
    totalEvents: 'My events', drafts: 'Drafts', pendingApproval: 'Awaiting approval', published: 'Published',
    rejected: 'Rejected', eventsAwaitingApproval: 'Events awaiting approval',
    registrationsAwaitingApproval: 'Registrations awaiting approval', publishedEvents: 'Published events',
    totalUsers: 'Users'
  };

  let me = null;       // logged-in user
  let pageCtx = null;  // current paginated list: { page, reload }

  // ------------------------------------------------------------------ helpers
  const $ = (sel) => app.querySelector(sel);
  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmt = (iso) => iso ? new Date(iso).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : '-';
  const label = (s) => String(s).replace(/_/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase());
  const badge = (s) => `<span class="badge s-${esc(s)}">${esc(label(s))}</span>`;
  const options = (values, selected, blank) =>
    (blank ? `<option value="">${esc(blank)}</option>` : '') +
    values.map((v) => `<option value="${v}" ${v === selected ? 'selected' : ''}>${esc(label(v))}</option>`).join('');
  const isPast = (iso) => new Date(iso) <= new Date();

  function toast(message, type) {
    const el = document.createElement('div');
    el.className = 'toast' + (type === 'error' ? ' error' : '');
    el.textContent = message;
    document.getElementById('toasts').appendChild(el);
    setTimeout(() => el.remove(), 4000);
  }

  async function api(path, opts = {}) {
    const { method = 'GET', body } = opts;
    const res = await fetch(path, {
      method,
      credentials: 'same-origin',
      headers: body ? { 'Content-Type': 'application/json' } : {},
      body: body ? JSON.stringify(body) : undefined
    });
    if (res.status === 204) return null;
    const isJson = (res.headers.get('content-type') || '').includes('json');
    const data = isJson ? await res.json() : null;
    if (!res.ok) {
      if (res.status === 401 && path !== '/api/auth/login') {
        me = null;
        renderNav();
        if (location.hash !== '#/login') location.hash = '#/login';
      }
      const err = new Error((data && data.message) || res.statusText || 'Request failed');
      err.fieldErrors = data && data.fieldErrors;
      err.status = res.status;
      throw err;
    }
    return data;
  }

  function pager(p) {
    if (p.totalPages <= 1) return '';
    return `<div class="pager">
      <button class="btn" data-action="page" data-delta="-1" ${p.page === 0 ? 'disabled' : ''}>Previous</button>
      <span>Page ${p.page + 1} of ${p.totalPages} (${p.totalElements} total)</span>
      <button class="btn" data-action="page" data-delta="1" ${p.page + 1 >= p.totalPages ? 'disabled' : ''}>Next</button>
    </div>`;
  }

  const refresh = () => (pageCtx ? pageCtx.reload() : route());

  function formError(form, err) {
    const box = form.querySelector('.form-error');
    if (!box) return toast(err.message, 'error');
    let html = esc(err.message);
    if (err.fieldErrors) {
      html += '<ul>' + Object.entries(err.fieldErrors).map(([f, m]) => `<li>${esc(f)}: ${esc(m)}</li>`).join('') + '</ul>';
    }
    box.className = 'form-error alert error';
    box.innerHTML = html;
  }

  // ------------------------------------------------------------------ navigation
  function renderNav() {
    if (!me) {
      nav.innerHTML = '<a href="#/login">Login</a><a href="#/register">Register</a>';
      return;
    }
    const links = [['#/dashboard', 'Dashboard'], ['#/events', 'Events']];
    if (me.role === 'STUDENT') links.push(['#/my-registrations', 'My registrations']);
    if (me.role === 'ORGANIZER') links.push(['#/my-events', 'My events'], ['#/events/new', 'New event']);
    if (me.role === 'ADMIN') {
      links.push(['#/admin/events', 'Event approvals'], ['#/admin/registrations', 'Registration approvals'],
        ['#/admin/users', 'Users']);
    }
    nav.innerHTML = links.map(([h, t]) =>
      `<a href="${h}" class="${location.hash === h ? 'active' : ''}">${t}</a>`).join('') +
      `<span class="spacer"></span><span class="who">${esc(me.fullName)} (${esc(label(me.role))})</span>` +
      '<button class="link" data-action="logout">Logout</button>';
  }

  // ------------------------------------------------------------------ auth views
  function viewLogin() {
    app.innerHTML = `<div class="card narrow"><h2>Sign in</h2>
      <form data-form="login" novalidate>
        <div class="form-error"></div>
        <div class="field"><label for="email">Email</label><input id="email" name="email" type="email" autocomplete="username" required></div>
        <div class="field"><label for="password">Password</label><input id="password" name="password" type="password" autocomplete="current-password" required></div>
        <button class="btn primary" type="submit">Login</button>
        <p class="meta">New student? <a href="#/register">Create an account</a>. Demo accounts are listed in the README.</p>
      </form></div>`;
  }

  function viewRegister() {
    app.innerHTML = `<div class="card narrow"><h2>Student registration</h2>
      <form data-form="register" novalidate>
        <div class="form-error"></div>
        <div class="field"><label for="fullName">Full name</label><input id="fullName" name="fullName" required></div>
        <div class="field"><label for="email">Email</label><input id="email" name="email" type="email" required></div>
        <div class="field"><label for="password">Password (min 8 characters)</label><input id="password" name="password" type="password" autocomplete="new-password" required></div>
        <button class="btn primary" type="submit">Create account</button>
        <p class="meta">Already registered? <a href="#/login">Sign in</a></p>
      </form></div>`;
  }

  // ------------------------------------------------------------------ dashboard
  async function viewDashboard() {
    const stats = await api('/api/dashboard');
    const cards = Object.entries(stats).map(([k, v]) =>
      `<div class="card stat"><div class="num">${v}</div><div class="label">${esc(STAT_LABELS[k] || k)}</div></div>`).join('');
    const quick = {
      STUDENT: '<a class="btn primary" href="#/events">Browse events</a> <a class="btn" href="#/my-registrations">My registrations &amp; certificates</a>',
      ORGANIZER: '<a class="btn primary" href="#/events/new">Create event</a> <a class="btn" href="#/my-events">Manage my events</a>',
      ADMIN: '<a class="btn primary" href="#/admin/events">Event approval queue</a> <a class="btn" href="#/admin/registrations">Registration approval queue</a>'
    }[me.role];
    app.innerHTML = `<h2>Welcome, ${esc(me.fullName)}</h2><div class="stats">${cards}</div><div class="actions">${quick}</div>`;
  }

  // ------------------------------------------------------------------ events (browse)
  async function viewEvents() {
    const st = pageCtx = { page: 0, keyword: '', category: '', from: '', to: '', includePast: false };
    app.innerHTML = `<h2>Events</h2>
      <form class="toolbar" data-form="event-filter">
        <div class="field"><label for="f-keyword">Search</label><input id="f-keyword" name="keyword" placeholder="Title, venue, description"></div>
        <div class="field"><label for="f-category">Category</label><select id="f-category" name="category">${options(CATEGORIES, '', 'All categories')}</select></div>
        <div class="field"><label for="f-from">From</label><input id="f-from" name="from" type="date"></div>
        <div class="field"><label for="f-to">To</label><input id="f-to" name="to" type="date"></div>
        <label class="checkbox"><input type="checkbox" name="includePast"> Include past events</label>
        <button class="btn primary" type="submit">Filter</button>
      </form><div id="list"></div>`;
    st.apply = (form) => {
      const f = new FormData(form);
      Object.assign(st, { page: 0, keyword: f.get('keyword'), category: f.get('category'),
        from: f.get('from'), to: f.get('to'), includePast: f.get('includePast') === 'on' });
      return st.reload();
    };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 9, includePast: st.includePast });
      ['keyword', 'category', 'from', 'to'].forEach((k) => st[k] && q.set(k, st[k]));
      const p = await api('/api/events?' + q);
      $('#list').innerHTML = p.content.length
        ? `<div class="grid">${p.content.map(eventCard).join('')}</div>${pager(p)}`
        : '<div class="card empty">No events match your filters.</div>';
    };
    await st.reload();
  }

  function eventCard(e) {
    return `<div class="card event-card">
      <div>${badge(e.category)}</div>
      <h3><a href="#/events/${e.id}">${esc(e.title)}</a></h3>
      <div class="meta">${fmt(e.eventDateTime)}</div>
      <div class="meta">${esc(e.venue)}</div>
      <div class="foot"><span class="meta">${e.availableSeats} of ${e.capacity} seats left</span>
        <a class="btn small" href="#/events/${e.id}">Details</a></div></div>`;
  }

  // ------------------------------------------------------------------ event detail
  async function viewEventDetail(id) {
    const e = await api(`/api/events/${id}`);
    let myReg = null;
    if (me.role === 'STUDENT') myReg = await api(`/api/events/${id}/my-registration`);
    const owner = me.role === 'ORGANIZER' && e.organizerId === me.id;
    const upcoming = !isPast(e.eventDateTime);
    const actions = [];

    if (me.role === 'STUDENT') {
      if (myReg && myReg.status !== 'CANCELLED') {
        actions.push(`<span>Your registration: ${badge(myReg.status)}</span>`);
        if (myReg.certificateAvailable) {
          actions.push(`<a class="btn ok" href="/api/registrations/${myReg.id}/certificate">Download certificate</a>`);
        }
        if (['PENDING', 'APPROVED'].includes(myReg.status) && upcoming) {
          actions.push(`<button class="btn danger" data-action="cancel-registration" data-id="${myReg.id}">Cancel registration</button>`);
        }
      } else if (myReg && myReg.status === 'REJECTED') {
        actions.push(badge('REJECTED'));
      } else if (e.status === 'PUBLISHED' && upcoming) {
        actions.push(e.availableSeats > 0
          ? `<button class="btn primary" data-action="register" data-id="${e.id}">Register</button>`
          : '<span class="badge s-CANCELLED">Event full</span>');
      }
    }
    if (owner) {
      if (['DRAFT', 'REJECTED'].includes(e.status)) actions.push(`<a class="btn" href="#/events/${e.id}/edit">Edit</a>`);
      if (e.status === 'DRAFT') actions.push(`<button class="btn primary" data-action="submit-event" data-id="${e.id}">Submit for approval</button>`);
    }
    if (owner || me.role === 'ADMIN') {
      actions.push(`<a class="btn" href="#/events/${e.id}/registrations">Registrations</a>`);
      if (e.status !== 'CANCELLED' && upcoming) actions.push(`<button class="btn danger" data-action="cancel-event" data-id="${e.id}">Cancel event</button>`);
    }
    if (me.role === 'ADMIN' && e.status === 'PENDING_APPROVAL') {
      actions.push(`<button class="btn ok" data-action="approve-event" data-id="${e.id}">Approve</button>`,
        `<button class="btn danger" data-action="reject-event" data-id="${e.id}">Reject</button>`);
    }

    app.innerHTML = `<p><a href="#/events">&larr; All events</a></p>
      <div class="card"><div>${badge(e.category)} ${badge(e.status)}</div>
        <h2>${esc(e.title)}</h2>
        <p class="meta"><strong>When:</strong> ${fmt(e.eventDateTime)} &nbsp; <strong>Where:</strong> ${esc(e.venue)}</p>
        <p class="meta"><strong>Organizer:</strong> ${esc(e.organizerName)} &nbsp; <strong>Seats:</strong> ${e.seatsTaken} taken, ${e.availableSeats} left of ${e.capacity}</p>
        <p class="desc">${esc(e.description)}</p>
        ${e.rejectionReason ? `<div class="alert error"><strong>Rejected:</strong> ${esc(e.rejectionReason)}</div>` : ''}
        <div class="actions">${actions.join('')}</div></div>`;
  }

  // ------------------------------------------------------------------ event form
  async function viewEventForm(id) {
    let e = { title: '', description: '', eventDateTime: '', venue: '', capacity: 50, category: 'WORKSHOP' };
    if (id) e = await api(`/api/events/${id}`);
    app.innerHTML = `<div class="card"><h2>${id ? 'Edit event' : 'New event'}</h2>
      <form data-form="event" data-id="${id || ''}" novalidate>
        <div class="form-error"></div>
        <div class="field"><label for="title">Title</label><input id="title" name="title" maxlength="150" value="${esc(e.title)}" required></div>
        <div class="field"><label for="description">Description</label><textarea id="description" name="description" maxlength="2000" required>${esc(e.description)}</textarea></div>
        <div class="grid">
          <div class="field"><label for="eventDateTime">Date and time</label><input id="eventDateTime" name="eventDateTime" type="datetime-local" value="${esc((e.eventDateTime || '').slice(0, 16))}" required></div>
          <div class="field"><label for="venue">Venue</label><input id="venue" name="venue" maxlength="150" value="${esc(e.venue)}" required></div>
          <div class="field"><label for="capacity">Capacity</label><input id="capacity" name="capacity" type="number" min="1" max="10000" value="${esc(e.capacity)}" required></div>
          <div class="field"><label for="category">Category</label><select id="category" name="category">${options(CATEGORIES, e.category)}</select></div>
        </div>
        <p class="meta">Events are saved as drafts. Submit a draft for approval from the event page; it goes live once an administrator approves it.</p>
        <button class="btn primary" type="submit">${id ? 'Save changes' : 'Create draft'}</button>
        <a class="btn" href="#/my-events">Cancel</a>
      </form></div>`;
  }

  // ------------------------------------------------------------------ organizer: my events
  async function viewMyEvents() {
    const st = pageCtx = { page: 0, status: '', keyword: '' };
    app.innerHTML = `<h2>My events</h2>
      <form class="toolbar" data-form="my-events-filter">
        <div class="field"><label for="f-keyword">Search</label><input id="f-keyword" name="keyword"></div>
        <div class="field"><label for="f-status">Status</label><select id="f-status" name="status">${options(EVENT_STATUSES, '', 'All statuses')}</select></div>
        <button class="btn primary" type="submit">Filter</button>
        <a class="btn" href="#/events/new">New event</a>
      </form><div id="list"></div>`;
    st.apply = (form) => {
      const f = new FormData(form);
      Object.assign(st, { page: 0, status: f.get('status'), keyword: f.get('keyword') });
      return st.reload();
    };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 10 });
      ['status', 'keyword'].forEach((k) => st[k] && q.set(k, st[k]));
      const p = await api('/api/events/mine?' + q);
      $('#list').innerHTML = p.content.length ? `<div class="table-wrap"><table>
        <tr><th>Title</th><th>When</th><th>Status</th><th>Seats</th><th>Actions</th></tr>
        ${p.content.map((e) => `<tr>
          <td><a href="#/events/${e.id}">${esc(e.title)}</a>${e.rejectionReason ? `<div class="meta">Rejected: ${esc(e.rejectionReason)}</div>` : ''}</td>
          <td>${fmt(e.eventDateTime)}</td><td>${badge(e.status)}</td><td>${e.seatsTaken}/${e.capacity}</td>
          <td><div class="actions">
            ${['DRAFT', 'REJECTED'].includes(e.status) ? `<a class="btn small" href="#/events/${e.id}/edit">Edit</a>` : ''}
            ${e.status === 'DRAFT' ? `<button class="btn small primary" data-action="submit-event" data-id="${e.id}">Submit</button>` : ''}
            <a class="btn small" href="#/events/${e.id}/registrations">Registrations</a>
            ${e.status !== 'CANCELLED' && !isPast(e.eventDateTime) ? `<button class="btn small danger" data-action="cancel-event" data-id="${e.id}">Cancel</button>` : ''}
          </div></td></tr>`).join('')}</table></div>${pager(p)}`
        : '<div class="card empty">No events found.</div>';
    };
    await st.reload();
  }

  // ------------------------------------------------------------------ organizer/admin: event registrations + attendance
  async function viewEventRegistrations(id) {
    const e = await api(`/api/events/${id}`);
    const st = pageCtx = { page: 0, status: '' };
    const started = isPast(e.eventDateTime);
    app.innerHTML = `<p><a href="#/events/${e.id}">&larr; ${esc(e.title)}</a></p>
      <h2>Registrations</h2>
      <p class="meta">${fmt(e.eventDateTime)} &middot; ${esc(e.venue)} &middot; ${e.seatsTaken}/${e.capacity} seats reserved.
        ${started ? '' : 'Attendance can be marked once the event has started.'}</p>
      <form class="toolbar" data-form="reg-filter">
        <div class="field"><label for="f-status">Status</label><select id="f-status" name="status">${options(REG_STATUSES, '', 'All statuses')}</select></div>
        <button class="btn primary" type="submit">Filter</button></form><div id="list"></div>`;
    st.apply = (form) => { st.page = 0; st.status = new FormData(form).get('status'); return st.reload(); };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 10 });
      if (st.status) q.set('status', st.status);
      const p = await api(`/api/events/${id}/registrations?` + q);
      $('#list').innerHTML = p.content.length ? `<div class="table-wrap"><table>
        <tr><th>Student</th><th>Status</th><th>Registered</th><th>Attended</th><th>Actions</th></tr>
        ${p.content.map((r) => `<tr>
          <td>${esc(r.studentName)}<div class="meta">${esc(r.studentEmail)}</div></td>
          <td>${badge(r.status)}${r.remarks ? `<div class="meta">${esc(r.remarks)}</div>` : ''}</td>
          <td>${fmt(r.registeredAt)}</td><td>${r.attended ? 'Yes' : 'No'}</td>
          <td><div class="actions">
            ${r.status === 'APPROVED' && started ? `<button class="btn small ${r.attended ? '' : 'ok'}" data-action="attendance" data-id="${r.id}" data-value="${!r.attended}">${r.attended ? 'Mark absent' : 'Mark present'}</button>` : ''}
            ${r.certificateAvailable ? `<a class="btn small" href="/api/registrations/${r.id}/certificate">Certificate</a>` : ''}
          </div></td></tr>`).join('')}</table></div>${pager(p)}`
        : '<div class="card empty">No registrations yet.</div>';
    };
    await st.reload();
  }

  // ------------------------------------------------------------------ student: my registrations
  async function viewMyRegistrations() {
    const st = pageCtx = { page: 0, status: '' };
    app.innerHTML = `<h2>My registrations</h2>
      <form class="toolbar" data-form="reg-filter">
        <div class="field"><label for="f-status">Status</label><select id="f-status" name="status">${options(REG_STATUSES, '', 'All statuses')}</select></div>
        <button class="btn primary" type="submit">Filter</button></form><div id="list"></div>`;
    st.apply = (form) => { st.page = 0; st.status = new FormData(form).get('status'); return st.reload(); };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 10 });
      if (st.status) q.set('status', st.status);
      const p = await api('/api/registrations/mine?' + q);
      $('#list').innerHTML = p.content.length ? `<div class="table-wrap"><table>
        <tr><th>Event</th><th>When</th><th>Status</th><th>Attended</th><th>Actions</th></tr>
        ${p.content.map((r) => `<tr>
          <td><a href="#/events/${r.eventId}">${esc(r.eventTitle)}</a><div class="meta">${esc(r.venue)}</div></td>
          <td>${fmt(r.eventDateTime)}</td>
          <td>${badge(r.status)}${r.remarks ? `<div class="meta">${esc(r.remarks)}</div>` : ''}</td>
          <td>${r.attended ? 'Yes' : 'No'}</td>
          <td><div class="actions">
            ${r.certificateAvailable ? `<a class="btn small ok" href="/api/registrations/${r.id}/certificate">Download certificate</a>` : ''}
            ${['PENDING', 'APPROVED'].includes(r.status) && !isPast(r.eventDateTime) ? `<button class="btn small danger" data-action="cancel-registration" data-id="${r.id}">Cancel</button>` : ''}
          </div></td></tr>`).join('')}</table></div>${pager(p)}`
        : '<div class="card empty">You have not registered for any event yet. <a href="#/events">Browse events</a>.</div>';
    };
    await st.reload();
  }

  // ------------------------------------------------------------------ admin: approval queues
  async function viewAdminEvents() {
    const st = pageCtx = { page: 0, status: 'PENDING_APPROVAL', keyword: '' };
    app.innerHTML = `<h2>Event approvals</h2>
      <form class="toolbar" data-form="admin-events-filter">
        <div class="field"><label for="f-keyword">Search</label><input id="f-keyword" name="keyword"></div>
        <div class="field"><label for="f-status">Status</label><select id="f-status" name="status">${options(EVENT_STATUSES, st.status, 'All statuses')}</select></div>
        <button class="btn primary" type="submit">Filter</button></form><div id="list"></div>`;
    st.apply = (form) => {
      const f = new FormData(form);
      Object.assign(st, { page: 0, status: f.get('status'), keyword: f.get('keyword') });
      return st.reload();
    };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 10 });
      ['status', 'keyword'].forEach((k) => st[k] && q.set(k, st[k]));
      const p = await api('/api/admin/events?' + q);
      $('#list').innerHTML = p.content.length ? `<div class="table-wrap"><table>
        <tr><th>Title</th><th>Organizer</th><th>When</th><th>Status</th><th>Reviewed</th><th>Actions</th></tr>
        ${p.content.map((e) => `<tr>
          <td><a href="#/events/${e.id}">${esc(e.title)}</a></td><td>${esc(e.organizerName)}</td>
          <td>${fmt(e.eventDateTime)}</td><td>${badge(e.status)}</td><td>${fmt(e.reviewedAt)}</td>
          <td><div class="actions">
            ${e.status === 'PENDING_APPROVAL' ? `<button class="btn small ok" data-action="approve-event" data-id="${e.id}">Approve</button>
              <button class="btn small danger" data-action="reject-event" data-id="${e.id}">Reject</button>` : ''}
          </div></td></tr>`).join('')}</table></div>${pager(p)}`
        : '<div class="card empty">Nothing in this queue.</div>';
    };
    await st.reload();
  }

  async function viewAdminRegistrations() {
    const st = pageCtx = { page: 0, status: 'PENDING' };
    app.innerHTML = `<h2>Registration approvals</h2>
      <form class="toolbar" data-form="reg-filter">
        <div class="field"><label for="f-status">Status</label><select id="f-status" name="status">${options(REG_STATUSES, st.status, 'All statuses')}</select></div>
        <button class="btn primary" type="submit">Filter</button></form><div id="list"></div>`;
    st.apply = (form) => { st.page = 0; st.status = new FormData(form).get('status'); return st.reload(); };
    st.reload = async () => {
      const q = new URLSearchParams({ page: st.page, size: 10 });
      if (st.status) q.set('status', st.status);
      const p = await api('/api/admin/registrations?' + q);
      $('#list').innerHTML = p.content.length ? `<div class="table-wrap"><table>
        <tr><th>Student</th><th>Event</th><th>Registered</th><th>Status</th><th>Actions</th></tr>
        ${p.content.map((r) => `<tr>
          <td>${esc(r.studentName)}<div class="meta">${esc(r.studentEmail)}</div></td>
          <td><a href="#/events/${r.eventId}">${esc(r.eventTitle)}</a><div class="meta">${fmt(r.eventDateTime)}</div></td>
          <td>${fmt(r.registeredAt)}</td>
          <td>${badge(r.status)}${r.reviewedByName ? `<div class="meta">by ${esc(r.reviewedByName)}, ${fmt(r.reviewedAt)}</div>` : ''}${r.remarks ? `<div class="meta">${esc(r.remarks)}</div>` : ''}</td>
          <td><div class="actions">
            ${r.status === 'PENDING' ? `<button class="btn small ok" data-action="approve-reg" data-id="${r.id}">Approve</button>
              <button class="btn small danger" data-action="reject-reg" data-id="${r.id}">Reject</button>` : ''}
          </div></td></tr>`).join('')}</table></div>${pager(p)}`
        : '<div class="card empty">Nothing in this queue.</div>';
    };
    await st.reload();
  }

  async function viewAdminUsers() {
    const st = pageCtx = { page: 0 };
    app.innerHTML = `<h2>Users</h2>
      <div class="card"><h3>Create user</h3>
        <form data-form="admin-user" novalidate>
          <div class="form-error"></div>
          <div class="grid">
            <div class="field"><label for="fullName">Full name</label><input id="fullName" name="fullName" required></div>
            <div class="field"><label for="email">Email</label><input id="email" name="email" type="email" required></div>
            <div class="field"><label for="password">Password (min 8)</label><input id="password" name="password" type="password" autocomplete="new-password" required></div>
            <div class="field"><label for="role">Role</label><select id="role" name="role">${options(['STUDENT', 'ORGANIZER', 'ADMIN'], 'ORGANIZER')}</select></div>
          </div>
          <button class="btn primary" type="submit">Create user</button>
        </form></div><div id="list" style="margin-top:16px"></div>`;
    st.reload = async () => {
      const p = await api(`/api/admin/users?page=${st.page}&size=10`);
      $('#list').innerHTML = `<div class="table-wrap"><table>
        <tr><th>Name</th><th>Email</th><th>Role</th><th>Created</th></tr>
        ${p.content.map((u) => `<tr><td>${esc(u.fullName)}</td><td>${esc(u.email)}</td><td>${badge(u.role)}</td><td>${fmt(u.createdAt)}</td></tr>`).join('')}
        </table></div>${pager(p)}`;
    };
    await st.reload();
  }

  // ------------------------------------------------------------------ actions (buttons)
  const askReason = (what) => {
    const reason = prompt(`Reason for rejecting this ${what}:`);
    return reason && reason.trim() ? reason.trim() : null;
  };

  const actions = {
    page: (el) => { pageCtx.page += Number(el.dataset.delta); return pageCtx.reload(); },
    logout: async () => {
      await api('/api/auth/logout', { method: 'POST' });
      me = null; renderNav(); location.hash = '#/login';
    },
    register: async (el) => {
      await api(`/api/events/${el.dataset.id}/registrations`, { method: 'POST' });
      toast('Registration submitted. It is pending administrator approval.');
      return route();
    },
    'cancel-registration': async (el) => {
      if (!confirm('Cancel this registration?')) return;
      await api(`/api/registrations/${el.dataset.id}/cancel`, { method: 'POST' });
      toast('Registration cancelled');
      return refresh();
    },
    'submit-event': async (el) => {
      await api(`/api/events/${el.dataset.id}/submit`, { method: 'POST' });
      toast('Event submitted for approval');
      return refresh();
    },
    'cancel-event': async (el) => {
      if (!confirm('Cancel this event? Active registrations will be cancelled too.')) return;
      await api(`/api/events/${el.dataset.id}/cancel`, { method: 'POST' });
      toast('Event cancelled');
      return refresh();
    },
    'approve-event': async (el) => {
      await api(`/api/admin/events/${el.dataset.id}/approve`, { method: 'POST' });
      toast('Event approved and published');
      return refresh();
    },
    'reject-event': async (el) => {
      const reason = askReason('event');
      if (!reason) return;
      await api(`/api/admin/events/${el.dataset.id}/reject`, { method: 'POST', body: { reason } });
      toast('Event rejected');
      return refresh();
    },
    'approve-reg': async (el) => {
      await api(`/api/admin/registrations/${el.dataset.id}/approve`, { method: 'POST' });
      toast('Registration approved');
      return refresh();
    },
    'reject-reg': async (el) => {
      const reason = askReason('registration');
      if (!reason) return;
      await api(`/api/admin/registrations/${el.dataset.id}/reject`, { method: 'POST', body: { reason } });
      toast('Registration rejected');
      return refresh();
    },
    attendance: async (el) => {
      await api(`/api/registrations/${el.dataset.id}/attendance`, { method: 'PATCH',
        body: { attended: el.dataset.value === 'true' } });
      toast('Attendance updated');
      return refresh();
    }
  };

  document.addEventListener('click', async (ev) => {
    const el = ev.target.closest('[data-action]');
    if (!el || !actions[el.dataset.action]) return;
    ev.preventDefault();
    try { await actions[el.dataset.action](el); } catch (err) { toast(err.message, 'error'); }
  });

  // ------------------------------------------------------------------ forms
  const forms = {
    login: async (form) => {
      const f = Object.fromEntries(new FormData(form));
      me = await api('/api/auth/login', { method: 'POST', body: { email: f.email, password: f.password } });
      renderNav();
      location.hash = '#/dashboard';
    },
    register: async (form) => {
      const f = Object.fromEntries(new FormData(form));
      await api('/api/auth/register', { method: 'POST', body: f });
      toast('Account created. Please sign in.');
      location.hash = '#/login';
    },
    event: async (form) => {
      const f = Object.fromEntries(new FormData(form));
      const body = { title: f.title, description: f.description, eventDateTime: f.eventDateTime,
        venue: f.venue, capacity: Number(f.capacity), category: f.category };
      const id = form.dataset.id;
      await api(id ? `/api/events/${id}` : '/api/events', { method: id ? 'PUT' : 'POST', body });
      toast(id ? 'Event updated' : 'Draft created. Submit it for approval when ready.');
      location.hash = '#/my-events';
    },
    'admin-user': async (form) => {
      const f = Object.fromEntries(new FormData(form));
      await api('/api/admin/users', { method: 'POST', body: f });
      toast('User created');
      form.reset();
      return pageCtx.reload();
    }
  };
  ['event-filter', 'my-events-filter', 'admin-events-filter', 'reg-filter'].forEach((name) => {
    forms[name] = (form) => pageCtx.apply(form);
  });

  document.addEventListener('submit', async (ev) => {
    const form = ev.target.closest('form[data-form]');
    if (!form || !forms[form.dataset.form]) return;
    ev.preventDefault();
    try { await forms[form.dataset.form](form); } catch (err) { formError(form, err); }
  });

  // ------------------------------------------------------------------ router
  const routes = [
    [/^#\/login$/, viewLogin, false],
    [/^#\/register$/, viewRegister, false],
    [/^#\/dashboard$/, viewDashboard],
    [/^#\/events$/, viewEvents],
    [/^#\/events\/new$/, () => viewEventForm(), 'ORGANIZER'],
    [/^#\/events\/(\d+)$/, viewEventDetail],
    [/^#\/events\/(\d+)\/edit$/, viewEventForm, 'ORGANIZER'],
    [/^#\/events\/(\d+)\/registrations$/, viewEventRegistrations, 'STAFF'],
    [/^#\/my-registrations$/, viewMyRegistrations, 'STUDENT'],
    [/^#\/my-events$/, viewMyEvents, 'ORGANIZER'],
    [/^#\/admin\/events$/, viewAdminEvents, 'ADMIN'],
    [/^#\/admin\/registrations$/, viewAdminRegistrations, 'ADMIN'],
    [/^#\/admin\/users$/, viewAdminUsers, 'ADMIN']
  ];

  function allowed(required) {
    if (required === undefined || required === false) return true;
    if (required === 'STAFF') return ['ORGANIZER', 'ADMIN'].includes(me.role);
    return me.role === required;
  }

  async function route() {
    pageCtx = null;
    const hash = location.hash || (me ? '#/dashboard' : '#/login');
    const match = routes.find(([re]) => re.test(hash));
    if (!match) { location.hash = me ? '#/dashboard' : '#/login'; return; }
    const [re, view, required] = match;
    if (required !== false && !me) { location.hash = '#/login'; return; }
    if (required === false && me) { location.hash = '#/dashboard'; return; }
    renderNav();
    if (!allowed(required)) {
      app.innerHTML = '<div class="alert error">You do not have access to this page.</div>';
      return;
    }
    try {
      const m = hash.match(re);
      await view(m && m[1] ? Number(m[1]) : undefined);
    } catch (err) {
      if (err.status !== 401) app.innerHTML = `<div class="alert error">${esc(err.message)}</div>`;
    }
  }

  window.addEventListener('hashchange', route);
  (async () => {
    try { me = await api('/api/auth/me'); } catch (e) { me = null; }
    renderNav();
    route();
  })();
})();
