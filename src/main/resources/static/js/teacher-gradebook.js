const MAX_GRADE = Number(document.body.dataset.maxGrade) || 12;
const rawTermId = document.body.dataset.selectedTermId;
const SELECTED_TERM_ID = rawTermId && rawTermId !== 'null' ? Number(rawTermId) : null;

let activeCellInput = null;
let pendingAutoFillSessionId = null;

const deleteColumnModalEl = document.getElementById('deleteColumnModal');
const deleteColumnModal = deleteColumnModalEl ? new bootstrap.Modal(deleteColumnModalEl) : null;

const autoFillModalEl = document.getElementById('autoFillSummaryModal');
const autoFillSummaryModal = autoFillModalEl ? new bootstrap.Modal(autoFillModalEl) : null;

function showSaveToast(text, isError = false) {
    const badge = document.getElementById('ajaxSaveIndicator');
    if (!badge) return;
    badge.classList.remove('d-none', 'bg-success', 'text-success', 'border-success', 'bg-danger', 'text-danger', 'border-danger');
    if (isError) {
        badge.classList.add('bg-danger', 'bg-opacity-10', 'text-danger', 'border-danger', 'border-opacity-25');
        badge.innerHTML = '<i class="fas fa-exclamation-circle me-1"></i><span>' + text + '</span>';
    } else {
        badge.classList.add('bg-success', 'bg-opacity-10', 'text-success', 'border-success', 'border-opacity-25');
        badge.innerHTML = '<i class="fas fa-check-circle me-1"></i><span>' + text + '</span>';
    }
    clearTimeout(window._saveToastTimer);
    window._saveToastTimer = setTimeout(() => badge.classList.add('d-none'), 2200);
}

function getLocalTodayIso() {
    const now = new Date();
    const yyyy = now.getFullYear();
    const mm = String(now.getMonth() + 1).padStart(2, '0');
    const dd = String(now.getDate()).padStart(2, '0');
    return `${yyyy}-${mm}-${dd}`;
}

function highlightTodayColumn() {
    const todayIso = getLocalTodayIso();
    let hasTodayCol = false;

    document.querySelectorAll('#gradebookMatrixTable thead th.gb-date-col').forEach(th => {
        const isToday = th.dataset.isoDate === todayIso;
        th.classList.toggle('gb-today-col', isToday);
        const todayWrap = th.querySelector('.js-col-today-wrap');
        if (todayWrap) {
            todayWrap.classList.toggle('d-none', !isToday);
        }
        if (isToday) {
            hasTodayCol = true;
        }
    });

    document.querySelectorAll('#gradebookMatrixTable tbody td.gb-date-col').forEach(td => {
        td.classList.toggle('gb-today-col', td.dataset.isoDate === todayIso);
    });

    document.querySelectorAll('#rightPageSection tbody tr').forEach(tr => {
        const isToday = tr.dataset.isoDate === todayIso;
        tr.classList.toggle('gb-today-row', isToday);
        const rowTodayWrap = tr.querySelector('.js-row-today-wrap');
        if (rowTodayWrap) {
            rowTodayWrap.classList.toggle('d-none', !isToday);
        }
    });

    const todayScrollBtn = document.getElementById('gbScrollTodayBtn');
    if (todayScrollBtn) {
        todayScrollBtn.classList.toggle('d-none', !hasTodayCol);
    }
}

function updateMatrixScrollState() {
    const wrapper = document.getElementById('gbMatrixWrapper');
    if (!wrapper) return;
    const canScrollLeft = wrapper.scrollLeft > 4;
    const canScrollRight = wrapper.scrollLeft + wrapper.clientWidth < wrapper.scrollWidth - 4;
    wrapper.classList.toggle('is-scrolled-left', canScrollLeft);
    wrapper.classList.toggle('is-scrolled-right', canScrollRight);

    const leftBtn = document.getElementById('gbScrollLeftBtn');
    const rightBtn = document.getElementById('gbScrollRightBtn');
    if (leftBtn) leftBtn.disabled = !canScrollLeft;
    if (rightBtn) rightBtn.disabled = !canScrollRight;
}

function scrollMatrixBy(offset) {
    const wrapper = document.getElementById('gbMatrixWrapper');
    if (!wrapper) return;
    wrapper.scrollBy({ left: offset, behavior: 'smooth' });
}

function scrollToTodayColumn() {
    const wrapper = document.getElementById('gbMatrixWrapper');
    const todayTh = document.querySelector('#gradebookMatrixTable thead th.gb-today-col');
    if (!wrapper || !todayTh) return;
    const stickyLeftWidth = 280;
    const targetScroll = Math.max(0, todayTh.offsetLeft - stickyLeftWidth - 40);
    wrapper.scrollTo({ left: targetScroll, behavior: 'smooth' });
}

function autoResizeTextarea(el) {
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = Math.max(el.scrollHeight, 36) + 'px';
}

function resizeAllRightTextareas() {
    document.querySelectorAll('.js-auto-resize').forEach(autoResizeTextarea);
}

function openDeleteColumnModal(btn) {
    if (!deleteColumnModal) return;
    document.getElementById('deleteColumnSessionId').value = btn.dataset.sessionId;
    document.getElementById('delColDateLabel').innerText = btn.dataset.sessionDate || '';

    const topic = (btn.dataset.sessionTopic || '').trim();
    const topicWrap = document.getElementById('delColTopicWrap');
    const topicLabel = document.getElementById('delColTopicLabel');
    if (topic) {
        topicLabel.innerText = topic;
        topicWrap.classList.remove('d-none');
    } else {
        topicWrap.classList.add('d-none');
    }
    deleteColumnModal.show();
}

function openAutoFillModal(btn) {
    pendingAutoFillSessionId = Number(btn.dataset.sessionId);
    const dateEl = document.getElementById('autoFillDateLabel');
    if (dateEl) {
        dateEl.innerText = btn.dataset.sessionDate || '';
    }
    if (autoFillSummaryModal) {
        autoFillSummaryModal.show();
    }
}

function syncSessionStatusUI(sessionId, isPlanned) {
    if (!sessionId || typeof isPlanned !== 'boolean') return;

    const thCol = document.querySelector(`#gradebookMatrixTable thead th.gb-date-col[data-session-id="${sessionId}"]`);
    if (thCol) {
        thCol.classList.toggle('gb-planned-col', isPlanned);
        thCol.dataset.isPlanned = String(isPlanned);
        const plannedWrap = thCol.querySelector('.js-col-planned-wrap');
        if (plannedWrap) {
            plannedWrap.classList.toggle('d-none', !isPlanned);
        }
        const baseTitle = (thCol.getAttribute('title') || '').replace(/\s*\[Заплановано\]$/, '');
        thCol.setAttribute('title', isPlanned ? `${baseTitle} [Заплановано]` : baseTitle);
    }

    document.querySelectorAll(`#gradebookMatrixTable tbody td.gb-date-col[data-session-id="${sessionId}"]`).forEach(td => {
        td.classList.toggle('gb-planned-col', isPlanned);
    });

    const rightRow = document.querySelector(`#rightPageSection tbody tr[data-session-id="${sessionId}"]`);
    if (rightRow) {
        rightRow.classList.toggle('gb-planned-row', isPlanned);
        const statusSelect = rightRow.querySelector('.js-session-status-select');
        if (statusSelect) {
            statusSelect.value = isPlanned ? 'PLANNED' : 'CONDUCTED';
            statusSelect.classList.toggle('status-select-planned', isPlanned);
            statusSelect.classList.toggle('status-select-conducted', !isPlanned);
        }
    }

    const allHeaders = document.querySelectorAll('#gradebookMatrixTable thead th.gb-date-col');
    if (allHeaders.length > 0) {
        let plannedCount = 0;
        allHeaders.forEach(th => {
            if (th.dataset.isPlanned === 'true') {
                plannedCount++;
            }
        });
        const conductedCount = allHeaders.length - plannedCount;
        const conductedEl = document.getElementById('jsConductedCount');
        const plannedEl = document.getElementById('jsPlannedCount');
        if (conductedEl) conductedEl.innerText = conductedCount;
        if (plannedEl) plannedEl.innerText = plannedCount;
    }
}

function styleCellInput(input) {
    const val = (input.value || '').trim().toUpperCase();
    input.classList.remove('gb-val-absent', 'gb-val-high', 'gb-val-good', 'gb-val-mid', 'gb-val-low');
    if (!val) return;
    if (val === 'Н' || val === 'ХВ' || val === 'ПП') {
        input.classList.add('gb-val-absent');
        return;
    }
    if (val === 'В' || val === 'ЗАР') {
        input.classList.add('gb-val-high');
        return;
    }
    if (val === 'Д' || val === 'ЗВ') {
        input.classList.add('gb-val-good');
        return;
    }
    if (val === 'С' || val === 'Н/А') {
        input.classList.add('gb-val-mid');
        return;
    }
    if (val === 'П') {
        input.classList.add('gb-val-low');
        return;
    }

    const num = Number(val);
    if (!isNaN(num) && num > 0) {
        const ratio = (num * 100) / MAX_GRADE;
        if (ratio >= 80) input.classList.add('gb-val-high');
        else if (ratio >= 58) input.classList.add('gb-val-good');
        else if (ratio >= 33) input.classList.add('gb-val-mid');
        else input.classList.add('gb-val-low');
    }
}

document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.gb-cell-input').forEach(styleCellInput);
    resizeAllRightTextareas();
    highlightTodayColumn();
    updateMatrixScrollState();

    if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(resizeAllRightTextareas);
    }

    window.addEventListener('resize', () => {
        updateMatrixScrollState();
        resizeAllRightTextareas();
    });
});

window.addEventListener('load', resizeAllRightTextareas);

function onCellFocus(input) {
    if (input.readOnly) return;
    activeCellInput = input;
    input.select();
    const pad = document.getElementById('gbQuickPad');
    if (pad) {
        const isSummary = input.dataset.isSummary === 'true';
        pad.querySelectorAll('.js-absence-btn').forEach(btn => {
            btn.classList.toggle('d-none', isSummary);
        });
        pad.querySelectorAll('.js-summary-btn').forEach(btn => {
            btn.classList.toggle('d-none', !isSummary);
        });
        pad.classList.remove('d-none');
        pad.classList.add('d-flex');
    }
}

function applyQuickValue(val) {
    if (!activeCellInput || activeCellInput.readOnly) return;
    activeCellInput.value = val;
    saveCellValue(activeCellInput);
    activeCellInput.focus();
}

function recalculateStudentRow(tr) {
    if (!tr) return;
    let weightedSum = 0;
    let totalWeight = 0;
    let totalMarked = 0;
    let presentCount = 0;

    tr.querySelectorAll('.gb-cell-input').forEach(inp => {
        const val = (inp.value || '').trim().toUpperCase();
        const isSummary = inp.dataset.isSummary === 'true';
        const weight = parseFloat(inp.dataset.weight || '1') || 1.0;

        if (val && !isSummary) {
            totalMarked++;
            if (val !== 'Н' && val !== 'ХВ' && val !== 'ПП') {
                presentCount++;
            }
        }
        const num = Number(val);
        if (!isSummary && !isNaN(num) && num > 0) {
            weightedSum += num * weight;
            totalWeight += weight;
        }
    });

    const avgCell = tr.querySelector('.js-student-avg');
    const attCell = tr.querySelector('.js-student-att');
    if (avgCell) {
        avgCell.innerText = totalWeight > 0 ? (weightedSum / totalWeight).toFixed(1) : '—';
    }
    if (attCell) {
        attCell.innerText = (totalMarked > 0 ? Math.round((presentCount * 100) / totalMarked) : 100) + '%';
    }
}

async function saveCellValue(input) {
    if (input.readOnly) return;
    const sessionId = Number(input.dataset.sessionId);
    const payload = {
        sessionId: sessionId,
        studentId: Number(input.dataset.studentId),
        value: (input.value || '').trim()
    };

    try {
        const resp = await fetch('/teacher/gradebook/record/save', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await resp.json();
        if (!resp.ok || !data.ok) {
            showSaveToast(data.error || 'Помилка збереження', true);
            return;
        }
        input.value = data.displayValue || '';
        styleCellInput(input);
        recalculateStudentRow(input.closest('tr'));
        if (typeof data.isPlanned === 'boolean') {
            syncSessionStatusUI(sessionId, data.isPlanned);
        }
        showSaveToast('Збережено');
    } catch (e) {
        showSaveToast('Помилка з’єднання', true);
    }
}

function handleCellKeydown(event, input) {
    const row = Number(input.dataset.row);
    const col = Number(input.dataset.col);
    let targetRow = row;
    let targetCol = col;

    if (event.key === 'ArrowUp') {
        targetRow = row - 1;
    } else if (event.key === 'ArrowDown' || event.key === 'Enter') {
        targetRow = row + 1;
    } else if (event.key === 'ArrowLeft') {
        targetCol = col - 1;
    } else if (event.key === 'ArrowRight') {
        targetCol = col + 1;
    } else {
        return;
    }

    const next = document.querySelector(`.gb-cell-input[data-row="${targetRow}"][data-col="${targetCol}"]`);
    if (next) {
        event.preventDefault();
        next.focus();
    }
}

async function updateSessionField(el, fieldName, value) {
    const sessionId = Number(el.dataset.sessionId);
    const payload = { sessionId: sessionId };
    payload[fieldName] = value;

    try {
        const resp = await fetch('/teacher/gradebook/session/update', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await resp.json();
        if (!resp.ok || !data.ok) {
            showSaveToast(data.error || 'Не вдалося оновити урок', true);
            return;
        }
        if (typeof data.isPlanned === 'boolean') {
            syncSessionStatusUI(sessionId, data.isPlanned);
        }
        if (fieldName === 'lessonDate') {
            const tr = el.closest('tr');
            if (tr) tr.dataset.isoDate = value;
            document.querySelectorAll(`#gradebookMatrixTable [data-session-id="${sessionId}"]`).forEach(cell => {
                cell.dataset.isoDate = value;
            });
            highlightTodayColumn();
        }
        showSaveToast('Дані уроку оновлено');
    } catch (e) {
        showSaveToast('Помилка з’єднання', true);
    }
}

async function confirmAutoFillSummary() {
    if (!pendingAutoFillSessionId) return;
    const sessionId = pendingAutoFillSessionId;
    if (autoFillSummaryModal) {
        autoFillSummaryModal.hide();
    }

    try {
        const resp = await fetch('/teacher/gradebook/summary/auto-fill', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ sessionId: sessionId, termId: SELECTED_TERM_ID })
        });
        const data = await resp.json();
        if (!resp.ok || !data.ok) {
            showSaveToast(data.error || 'Помилка авторозрахунку', true);
            return;
        }
        const gradesMap = data.grades || {};
        Object.entries(gradesMap).forEach(([stId, gradeVal]) => {
            const inp = document.querySelector(`.gb-cell-input[data-session-id="${sessionId}"][data-student-id="${stId}"]`);
            if (inp) {
                inp.value = gradeVal;
                styleCellInput(inp);
            }
        });
        if (typeof data.isPlanned === 'boolean') {
            syncSessionStatusUI(sessionId, data.isPlanned);
        }
        showSaveToast('Підсумкові бали розраховано');
    } catch (e) {
        showSaveToast('Помилка з’єднання', true);
    }
}