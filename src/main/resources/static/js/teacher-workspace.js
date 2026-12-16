function toggleTeacherSidebar() {
    const sidebar = document.getElementById('twSidebar');
    const backdrop = document.getElementById('twSidebarBackdrop');
    if (sidebar) sidebar.classList.toggle('open');
    if (backdrop) backdrop.classList.toggle('show');
}

function dismissFloatingAlert(alertEl) {
    if (!alertEl || alertEl.dataset.closing === 'true') return;
    alertEl.dataset.closing = 'true';
    alertEl.classList.add('is-hiding');
    setTimeout(() => {
        alertEl.remove();
        const overlay = document.getElementById('twAlertOverlay');
        if (overlay && overlay.children.length === 0) {
            overlay.remove();
        }
    }, 300);
}

function bindFloatingAlertLifecycle(alertEl, durationMs = 5000) {
    if (!alertEl || alertEl.dataset.lifecycleBound === 'true') return;
    alertEl.dataset.lifecycleBound = 'true';

    let remaining = durationMs;
    let startTime = Date.now();
    let timerId = setTimeout(() => dismissFloatingAlert(alertEl), remaining);

    alertEl.addEventListener('mouseenter', () => {
        clearTimeout(timerId);
        remaining -= (Date.now() - startTime);
    });

    alertEl.addEventListener('mouseleave', () => {
        if (remaining <= 0) {
            dismissFloatingAlert(alertEl);
            return;
        }
        startTime = Date.now();
        timerId = setTimeout(() => dismissFloatingAlert(alertEl), remaining);
    });
}

function initFloatingAlerts(durationMs = 5000) {
    const alerts = document.querySelectorAll('.alert-modern:not(.d-none)');
    if (!alerts.length) {
        const emptyOverlay = document.getElementById('twAlertOverlay');
        if (emptyOverlay && emptyOverlay.children.length === 0) {
            emptyOverlay.remove();
        }
        return;
    }

    let overlay = document.getElementById('twAlertOverlay');
    if (!overlay) {
        overlay = document.createElement('div');
        overlay.id = 'twAlertOverlay';
        overlay.className = 'tw-alert-overlay';
        document.body.appendChild(overlay);
    }

    alerts.forEach(alertEl => {
        if (alertEl.parentElement !== overlay) {
            overlay.appendChild(alertEl);
        }
        bindFloatingAlertLifecycle(alertEl, durationMs);
    });
}

function showWorkspaceToast(message, type = 'success', durationMs = 5000) {
    let overlay = document.getElementById('twAlertOverlay');
    if (!overlay) {
        overlay = document.createElement('div');
        overlay.id = 'twAlertOverlay';
        overlay.className = 'tw-alert-overlay';
        document.body.appendChild(overlay);
    }

    const iconClass = type === 'danger'
        ? 'fas fa-exclamation-triangle'
        : (type === 'warning' ? 'fas fa-exclamation-circle' : 'fas fa-check-circle');

    const alertEl = document.createElement('div');
    alertEl.className = `alert alert-modern alert-${type} d-flex align-items-center`;
    alertEl.setAttribute('role', 'alert');

    const icon = document.createElement('i');
    icon.className = `${iconClass} me-2 fs-5`;

    const text = document.createElement('span');
    text.textContent = message;

    const closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'btn-close ms-auto';
    closeBtn.setAttribute('aria-label', 'Закрити');
    closeBtn.addEventListener('click', () => dismissFloatingAlert(alertEl));

    alertEl.appendChild(icon);
    alertEl.appendChild(text);
    alertEl.appendChild(closeBtn);
    overlay.appendChild(alertEl);

    bindFloatingAlertLifecycle(alertEl, durationMs);
}

document.addEventListener('DOMContentLoaded', () => {
    initFloatingAlerts(5000);
});