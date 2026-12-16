(() => {
    const API_BASE = '/teacher/api/notifications';
    const state = {
        items: [],
        unreadCount: 0,
        filter: 'all',
        eventSource: null,
        reconnectTimer: null
    };

    function getCategoryMeta(category) {
        switch (category) {
            case 'MY_SUBSTITUTION':
                return { icon: 'fas fa-user-clock', cls: 'cat-my-sub', badge: 'Заміна' };
            case 'CLASS_SUBSTITUTION':
                return { icon: 'fas fa-users', cls: 'cat-class-sub', badge: 'Заміна у класі' };
            case 'SCHEDULE_CHANGE':
                return { icon: 'fas fa-calendar-alt', cls: 'cat-schedule', badge: 'Розклад' };
            default:
                return { icon: 'fas fa-bell', cls: 'cat-general', badge: 'Сповіщення' };
        }
    }

    function updateCounters() {
        const badge = document.getElementById('twNotifBadge');
        const headerCount = document.getElementById('twNotifHeaderCount');
        const markAllBtn = document.getElementById('twNotifMarkAllBtn');

        const count = Math.max(0, Number(state.unreadCount) || 0);
        const label = count > 99 ? '99+' : String(count);

        if (badge) {
            badge.textContent = label;
            badge.classList.toggle('d-none', count === 0);
        }
        if (headerCount) {
            headerCount.textContent = label;
            headerCount.classList.toggle('d-none', count === 0);
        }
        if (markAllBtn) {
            markAllBtn.classList.toggle('d-none', count === 0);
        }
    }

    function renderList() {
        const listEl = document.getElementById('twNotifList');
        if (!listEl) return;

        const visibleItems = state.filter === 'unread'
            ? state.items.filter(item => !item.isRead)
            : state.items;

        listEl.innerHTML = '';

        if (!visibleItems.length) {
            const empty = document.createElement('div');
            empty.className = 'tw-notif-empty';

            const icon = document.createElement('i');
            icon.className = 'fas fa-check-circle fa-2x text-success opacity-50 mb-2';

            const text = document.createElement('div');
            text.className = 'small fw-medium text-muted';
            text.textContent = state.filter === 'unread'
                ? 'Усі сповіщення прочитано'
                : 'Сповіщень поки немає';

            empty.appendChild(icon);
            empty.appendChild(text);
            listEl.appendChild(empty);
            return;
        }

        visibleItems.forEach(item => {
            const meta = getCategoryMeta(item.category);
            const link = document.createElement('a');
            link.href = item.actionUrl || '/teacher/schedule';
            link.className = `tw-notif-item${item.isRead ? '' : ' is-unread'}`;

            const iconWrap = document.createElement('div');
            iconWrap.className = `tw-notif-icon ${meta.cls}`;
            const icon = document.createElement('i');
            icon.className = meta.icon;
            iconWrap.appendChild(icon);

            const body = document.createElement('div');
            body.className = 'flex-grow-1 min-w-0';

            const topRow = document.createElement('div');
            topRow.className = 'd-flex align-items-center justify-content-between gap-2 mb-1';

            const titleEl = document.createElement('div');
            titleEl.className = 'fw-bold text-dark text-truncate';
            titleEl.style.fontSize = '0.84rem';
            titleEl.textContent = item.title || meta.badge;

            const timeEl = document.createElement('span');
            timeEl.className = 'text-muted flex-shrink-0';
            timeEl.style.fontSize = '0.72rem';
            timeEl.textContent = item.timeLabel || '';

            topRow.appendChild(titleEl);
            topRow.appendChild(timeEl);

            const msgEl = document.createElement('div');
            msgEl.className = 'text-secondary';
            msgEl.style.fontSize = '0.8rem';
            msgEl.style.lineHeight = '1.35';
            msgEl.textContent = item.message || '';

            body.appendChild(topRow);
            body.appendChild(msgEl);

            link.appendChild(iconWrap);
            link.appendChild(body);

            if (!item.isRead) {
                const dot = document.createElement('span');
                dot.className = 'tw-notif-dot';
                dot.title = 'Непрочитане';
                link.appendChild(dot);
            }

            link.addEventListener('click', (e) => {
                if (!item.isRead && item.id) {
                    e.preventDefault();
                    const targetUrl = link.href;
                    markAsRead(item.id).finally(() => {
                        window.location.href = targetUrl;
                    });
                }
            });

            listEl.appendChild(link);
        });
    }

    function showLiveNotificationToast(item) {
        let overlay = document.getElementById('twAlertOverlay');
        if (!overlay) {
            overlay = document.createElement('div');
            overlay.id = 'twAlertOverlay';
            overlay.className = 'tw-alert-overlay';
            document.body.appendChild(overlay);
        }

        const meta = getCategoryMeta(item.category);

        const alertEl = document.createElement('div');
        alertEl.className = 'alert alert-modern tw-live-toast d-flex align-items-start gap-2';
        alertEl.setAttribute('role', 'alert');

        const iconWrap = document.createElement('div');
        iconWrap.className = `tw-notif-icon ${meta.cls}`;
        const icon = document.createElement('i');
        icon.className = meta.icon;
        iconWrap.appendChild(icon);

        const content = document.createElement('div');
        content.className = 'flex-grow-1 min-w-0';

        const title = document.createElement('div');
        title.className = 'fw-bold text-dark';
        title.style.fontSize = '0.86rem';
        title.textContent = item.title || 'Нове сповіщення';

        const msg = document.createElement('div');
        msg.className = 'text-secondary mt-1';
        msg.style.fontSize = '0.81rem';
        msg.textContent = item.message || '';

        content.appendChild(title);
        content.appendChild(msg);

        if (item.actionUrl) {
            const actionLink = document.createElement('a');
            actionLink.href = item.actionUrl;
            actionLink.className = 'd-inline-block mt-2 small fw-semibold text-primary text-decoration-none';
            actionLink.textContent = 'Переглянути';
            actionLink.addEventListener('click', (e) => {
                if (item.id && !item.isRead) {
                    e.preventDefault();
                    markAsRead(item.id).finally(() => {
                        window.location.href = item.actionUrl;
                    });
                }
            });
            content.appendChild(actionLink);
        }

        const closeBtn = document.createElement('button');
        closeBtn.type = 'button';
        closeBtn.className = 'btn-close ms-1';
        closeBtn.setAttribute('aria-label', 'Закрити');
        closeBtn.addEventListener('click', () => {
            if (typeof dismissFloatingAlert === 'function') {
                dismissFloatingAlert(alertEl);
            } else {
                alertEl.remove();
            }
        });

        alertEl.appendChild(iconWrap);
        alertEl.appendChild(content);
        alertEl.appendChild(closeBtn);
        overlay.appendChild(alertEl);

        if (typeof bindFloatingAlertLifecycle === 'function') {
            bindFloatingAlertLifecycle(alertEl, 7000);
        }
    }

    async function fetchInitialNotifications() {
        try {
            const resp = await fetch(API_BASE, {
                headers: { 'Accept': 'application/json' }
            });
            if (!resp.ok) return;
            const data = await resp.json();
            state.items = Array.isArray(data.items) ? data.items : [];
            state.unreadCount = Number(data.unreadCount) || 0;
            updateCounters();
            renderList();
        } catch (err) {
            console.error('Не вдалося завантажити сповіщення:', err);
        }
    }

    async function markAsRead(id) {
        try {
            const resp = await fetch(`${API_BASE}/${id}/read`, { method: 'POST' });
            if (!resp.ok) return;
            const data = await resp.json();
            const target = state.items.find(i => i.id === id);
            if (target) {
                target.isRead = true;
            }
            state.unreadCount = Number(data.unreadCount ?? Math.max(0, state.unreadCount - 1));
            updateCounters();
            renderList();
        } catch (err) {
            console.error('Не вдалося позначити сповіщення прочитаним:', err);
        }
    }

    async function markAllAsRead() {
        try {
            const resp = await fetch(`${API_BASE}/read-all`, { method: 'POST' });
            if (!resp.ok) return;
            state.items.forEach(i => { i.isRead = true; });
            state.unreadCount = 0;
            updateCounters();
            renderList();
        } catch (err) {
            console.error('Не вдалося позначити всі сповіщення прочитаними:', err);
        }
    }

    function connectSse() {
        if (state.eventSource) {
            state.eventSource.close();
        }

        const es = new EventSource(`${API_BASE}/stream`);
        state.eventSource = es;

        es.addEventListener('teacher_notification', (event) => {
            try {
                const incoming = JSON.parse(event.data);
                if (!incoming || !incoming.id) return;

                const exists = state.items.some(i => i.id === incoming.id);
                if (!exists) {
                    state.items.unshift(incoming);
                    if (state.items.length > 30) {
                        state.items.pop();
                    }
                    if (!incoming.isRead) {
                        state.unreadCount += 1;
                    }
                    updateCounters();
                    renderList();
                    showLiveNotificationToast(incoming);
                }
            } catch (err) {
                console.error('Помилка розбору SSE-сповіщення:', err);
            }
        });

        es.onerror = () => {
            es.close();
            clearTimeout(state.reconnectTimer);
            state.reconnectTimer = setTimeout(connectSse, 5000);
        };
    }

    document.addEventListener('DOMContentLoaded', () => {
        if (!document.getElementById('twNotifWrapper')) return;

        document.querySelectorAll('[data-notif-filter]').forEach(btn => {
            btn.addEventListener('click', () => {
                document.querySelectorAll('[data-notif-filter]').forEach(b => b.classList.remove('active'));
                btn.classList.add('active');
                state.filter = btn.dataset.notifFilter || 'all';
                renderList();
            });
        });

        const markAllBtn = document.getElementById('twNotifMarkAllBtn');
        if (markAllBtn) {
            markAllBtn.addEventListener('click', (e) => {
                e.preventDefault();
                markAllAsRead();
            });
        }

        fetchInitialNotifications();
        connectSse();
    });

    window.addEventListener('beforeunload', () => {
        if (state.eventSource) {
            state.eventSource.close();
        }
    });
})();