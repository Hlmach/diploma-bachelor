const MAX_GRADE = Number(document.body.dataset.maxGrade) || 12;
const LESSON_LABEL = document.body.dataset.lessonLabel || 'Урок';

const lessonModalEl = document.getElementById('lessonModal');
const groupLessonModalEl = document.getElementById('groupLessonModal');
const sessionDetailsModalEl = document.getElementById('sessionDetailsModal');
const deleteLessonModalEl = document.getElementById('deleteLessonModal');
const deleteGroupSessionModalEl = document.getElementById('deleteGroupSessionModal');
const bulkDeleteLessonsModalEl = document.getElementById('bulkDeleteLessonsModal');

const lessonModal = lessonModalEl ? new bootstrap.Modal(lessonModalEl) : null;
const groupLessonModal = groupLessonModalEl ? new bootstrap.Modal(groupLessonModalEl) : null;
const sessionDetailsModal = sessionDetailsModalEl ? new bootstrap.Modal(sessionDetailsModalEl) : null;
const deleteLessonModal = deleteLessonModalEl ? new bootstrap.Modal(deleteLessonModalEl) : null;
const deleteGroupSessionModal = deleteGroupSessionModalEl ? new bootstrap.Modal(deleteGroupSessionModalEl) : null;
const bulkDeleteLessonsModal = bulkDeleteLessonsModalEl ? new bootstrap.Modal(bulkDeleteLessonsModalEl) : null;

function ensureSelectHasOption(selectEl, code) {
    if (!selectEl || !code) return;
    const exists = Array.from(selectEl.options).some(opt => opt.value === code);
    if (!exists) {
        const opt = document.createElement('option');
        opt.value = code;
        opt.text = code;
        selectEl.appendChild(opt);
    }
    selectEl.value = code;
}

function autoPromoteIndividualToConducted() {
    const statusSelect = document.getElementById('lessonStatus');
    if (statusSelect && statusSelect.value === 'PLANNED') {
        statusSelect.value = 'CONDUCTED';
    }
}

function autoPromoteGroupToConducted() {
    const statusSelect = document.getElementById('groupLessonStatus');
    if (statusSelect && statusSelect.value === 'PLANNED') {
        statusSelect.value = 'CONDUCTED';
    }
}

document.getElementById('grade')?.addEventListener('input', function () {
    if (this.value && Number(this.value) > 0) {
        autoPromoteIndividualToConducted();
    }
});

document.getElementById('isPresent')?.addEventListener('change', function () {
    if (!this.checked) {
        autoPromoteIndividualToConducted();
    }
});

function openNewLessonModal() {
    if (!lessonModal) return;
    document.getElementById('lessonId').value = '';
    document.getElementById('lessonForm').reset();
    document.getElementById('modalTitle').innerText = 'Новий запис (' + LESSON_LABEL + ')';
    document.getElementById('lessonStatus').value = 'CONDUCTED';
    document.getElementById('isPresent').checked = true;
    document.getElementById('deleteLessonBtn').classList.add('d-none');

    const now = new Date();
    now.setMinutes(now.getMinutes() - now.getTimezoneOffset());
    document.getElementById('lessonDate').value = now.toISOString().slice(0, 16);

    lessonModal.show();
}

function renderGroupRosterRows(rosterItems) {
    const tbody = document.getElementById('groupLessonStudentsBody');
    const counter = document.getElementById('groupRosterCounter');
    const submitBtn = document.getElementById('groupLessonSubmitBtn');
    tbody.innerHTML = '';

    counter.innerText = rosterItems.length + ' учнів';
    submitBtn.disabled = (rosterItems.length === 0);

    if (rosterItems.length === 0) {
        const emptyTr = document.createElement('tr');
        const emptyTd = document.createElement('td');
        emptyTd.colSpan = 3;
        emptyTd.className = 'text-center py-3 text-muted';
        emptyTd.innerText = 'У цій групі ще немає учнів';
        emptyTr.appendChild(emptyTd);
        tbody.appendChild(emptyTr);
        return;
    }

    rosterItems.forEach(item => {
        const tr = document.createElement('tr');

        const nameTd = document.createElement('td');
        nameTd.className = 'ps-3 fw-medium text-dark';
        const hiddenId = document.createElement('input');
        hiddenId.type = 'hidden';
        hiddenId.name = 'studentIds';
        hiddenId.value = item.id;
        const nameSpan = document.createElement('span');
        nameSpan.innerText = item.name;
        nameTd.appendChild(hiddenId);
        nameTd.appendChild(nameSpan);

        const presentTd = document.createElement('td');
        presentTd.className = 'text-center';
        const switchDiv = document.createElement('div');
        switchDiv.className = 'form-check form-switch d-inline-block';
        const presentInput = document.createElement('input');
        presentInput.className = 'form-check-input';
        presentInput.type = 'checkbox';
        presentInput.name = 'presentStudentIds';
        presentInput.value = item.id;
        presentInput.checked = item.present;
        presentInput.addEventListener('change', function () {
            if (!this.checked) {
                autoPromoteGroupToConducted();
            }
        });
        switchDiv.appendChild(presentInput);
        presentTd.appendChild(switchDiv);

        const gradeTd = document.createElement('td');
        gradeTd.className = 'text-center pe-2';
        const gradeInput = document.createElement('input');
        gradeInput.type = 'number';
        gradeInput.name = 'grades';
        gradeInput.className = 'form-control form-control-sm bg-light border-0 text-center fw-bold tabular-nums';
        gradeInput.min = '1';
        gradeInput.max = String(MAX_GRADE);
        gradeInput.placeholder = '—';
        if (item.grade !== null && item.grade !== '') {
            gradeInput.value = item.grade;
        }
        gradeInput.addEventListener('input', function () {
            if (this.value && Number(this.value) > 0) {
                autoPromoteGroupToConducted();
            }
        });
        gradeTd.appendChild(gradeInput);

        tr.appendChild(nameTd);
        tr.appendChild(presentTd);
        tr.appendChild(gradeTd);
        tbody.appendChild(tr);
    });
}

function openNewGroupLessonModal() {
    if (!groupLessonModal) return;
    document.getElementById('groupLessonForm').reset();
    document.getElementById('groupSessionId').value = '';
    document.getElementById('groupLessonStatus').value = 'CONDUCTED';
    document.getElementById('groupLessonModalTitle').innerHTML = '<i class="fas fa-users me-2"></i>Нове групове заняття';
    document.getElementById('groupLessonSubmitBtn').innerHTML = '<i class="fas fa-save me-2"></i>Зберегти групове заняття';

    const now = new Date();
    now.setMinutes(now.getMinutes() - now.getTimezoneOffset());
    document.getElementById('groupLessonDate').value = now.toISOString().slice(0, 16);

    const items = Array.from(document.querySelectorAll('#current-group-students .current-group-student-item')).map(el => ({
        id: el.getAttribute('data-student-id'),
        name: el.getAttribute('data-student'),
        present: true,
        grade: ''
    }));
    renderGroupRosterRows(items);

    groupLessonModal.show();
}

function editGroupSession(button) {
    if (!groupLessonModal) return;
    const sessionId = button.getAttribute('data-session-id');
    const currentStatus = (button.getAttribute('data-status') || 'CONDUCTED').toUpperCase();
    document.getElementById('groupSessionId').value = sessionId;
    document.getElementById('groupLessonDate').value = button.getAttribute('data-iso-date');
    ensureSelectHasOption(document.getElementById('groupLessonType'), button.getAttribute('data-type'));
    document.getElementById('groupLessonStatus').value = (currentStatus === 'PLANNED') ? 'PLANNED' : 'CONDUCTED';
    document.getElementById('groupLessonTopic').value = button.getAttribute('data-topic') || '';
    document.getElementById('groupLessonHomework').value = button.getAttribute('data-homework') || '';

    if (currentStatus === 'PLANNED') {
        document.getElementById('groupLessonModalTitle').innerHTML = '<i class="fas fa-calendar-check me-2"></i>Проведення запланованого заняття';
        document.getElementById('groupLessonSubmitBtn').innerHTML = '<i class="fas fa-check-circle me-2"></i>Зберегти відомість';
    } else {
        document.getElementById('groupLessonModalTitle').innerHTML = '<i class="fas fa-list-check me-2"></i>Відомість заняття';
        document.getElementById('groupLessonSubmitBtn').innerHTML = '<i class="fas fa-save me-2"></i>Оновити відомість';
    }

    const container = document.getElementById('session-records-' + sessionId);
    const sessionItems = container ? Array.from(container.querySelectorAll('.session-rec-item')) : [];
    const rosterMap = new Map();

    sessionItems.forEach(el => {
        const stId = el.getAttribute('data-student-id');
        rosterMap.set(stId, {
            id: stId,
            name: el.getAttribute('data-student'),
            present: el.getAttribute('data-present') === 'true',
            grade: el.getAttribute('data-grade') || ''
        });
    });

    document.querySelectorAll('#current-group-students .current-group-student-item').forEach(el => {
        const stId = el.getAttribute('data-student-id');
        if (!rosterMap.has(stId)) {
            rosterMap.set(stId, {
                id: stId,
                name: el.getAttribute('data-student'),
                present: currentStatus === 'PLANNED',
                grade: ''
            });
        }
    });

    const mergedRoster = Array.from(rosterMap.values()).sort((a, b) => a.name.localeCompare(b.name, 'uk'));
    renderGroupRosterRows(mergedRoster);

    groupLessonModal.show();
}

function viewGroupSessionDetails(button) {
    if (!sessionDetailsModal) return;
    const sessionId = button.getAttribute('data-session-id');
    const canEdit = button.getAttribute('data-can-edit') === 'true';
    const isPlanned = button.getAttribute('data-planned') === 'true';
    document.getElementById('sdDate').innerText = button.getAttribute('data-date');
    document.getElementById('sdTopic').innerText = button.getAttribute('data-topic') || 'Без теми';
    document.getElementById('sdHomework').innerText = button.getAttribute('data-homework') || 'Без домашнього завдання';

    const statusBadge = document.getElementById('sdStatusBadge');
    if (statusBadge) {
        statusBadge.classList.toggle('d-none', !isPlanned);
    }

    const container = document.getElementById('session-records-' + sessionId);
    const items = container ? container.querySelectorAll('.session-rec-item') : [];
    const tbody = document.getElementById('sdTableBody');
    tbody.innerHTML = '';

    items.forEach(item => {
        const st = item.getAttribute('data-student');
        const present = item.getAttribute('data-present') === 'true';
        const grade = item.getAttribute('data-grade');

        const tr = document.createElement('tr');

        const nameTd = document.createElement('td');
        nameTd.className = 'fw-medium';
        nameTd.innerText = st;

        const presentTd = document.createElement('td');
        presentTd.className = 'text-center';
        if (isPlanned) {
            presentTd.innerHTML = '<span class="text-muted small">План</span>';
        } else {
            presentTd.innerHTML = present
                ? '<i class="fas fa-check-circle text-success"></i>'
                : '<i class="fas fa-times-circle text-danger"></i>';
        }

        const gradeTd = document.createElement('td');
        gradeTd.className = 'text-center';
        if (grade) {
            const ratio = (Number(grade) * 100) / MAX_GRADE;
            const badgeColor = ratio >= 80 ? 'bg-success' : (ratio >= 58 ? 'bg-primary' : (ratio >= 33 ? 'bg-warning text-dark' : 'bg-danger'));
            const badge = document.createElement('span');
            badge.className = 'badge rounded-pill tabular-nums ' + badgeColor;
            badge.innerText = grade;
            gradeTd.appendChild(badge);
        } else {
            const dash = document.createElement('span');
            dash.className = 'text-muted';
            dash.innerText = '—';
            gradeTd.appendChild(dash);
        }

        tr.appendChild(nameTd);
        tr.appendChild(presentTd);
        tr.appendChild(gradeTd);
        tbody.appendChild(tr);
    });

    const editBtn = document.getElementById('sdEditBtn');
    const closeBtn = document.getElementById('sdCloseBtn');
    if (canEdit) {
        editBtn.classList.remove('d-none');
        closeBtn.classList.remove('w-100');
        closeBtn.classList.add('w-50');
        editBtn.innerHTML = isPlanned
            ? '<i class="fas fa-check me-1"></i> Провести заняття'
            : '<i class="fas fa-pen me-1"></i> Редагувати';
        editBtn.onclick = function () {
            sessionDetailsModal.hide();
            const editBtnRow = document.getElementById('edit-session-btn-' + sessionId);
            if (editBtnRow) {
                editGroupSession(editBtnRow);
            }
        };
    } else {
        editBtn.classList.add('d-none');
        closeBtn.classList.remove('w-50');
        closeBtn.classList.add('w-100');
    }

    sessionDetailsModal.show();
}

function editLesson(button) {
    if (!lessonModal) return;
    const id = button.getAttribute('data-id');
    const date = button.getAttribute('data-date');
    const type = button.getAttribute('data-type');
    const status = (button.getAttribute('data-status') || 'CONDUCTED').toUpperCase();
    const topic = button.getAttribute('data-topic');
    const homework = button.getAttribute('data-homework');
    const grade = button.getAttribute('data-grade');
    const isPresent = button.getAttribute('data-is-present');

    document.getElementById('lessonId').value = id;
    document.getElementById('lessonDate').value = date;
    ensureSelectHasOption(document.getElementById('lessonType'), type);
    document.getElementById('lessonStatus').value = (status === 'PLANNED') ? 'PLANNED' : 'CONDUCTED';
    document.getElementById('topic').value = topic || '';
    document.getElementById('homework').value = homework || '';
    document.getElementById('grade').value = grade || '';
    document.getElementById('isPresent').checked = (String(isPresent).toLowerCase() === 'true');

    document.getElementById('modalTitle').innerText = (status === 'PLANNED')
        ? 'Проведення запланованого заняття (' + LESSON_LABEL + ')'
        : 'Редагувати запис (' + LESSON_LABEL + ')';
    document.getElementById('deleteLessonBtn').classList.remove('d-none');

    lessonModal.show();
}

function confirmDeleteLesson() {
    if (lessonModal) lessonModal.hide();
    if (deleteLessonModal) deleteLessonModal.show();
}

function submitDeleteLesson() {
    const id = document.getElementById('lessonId').value;
    document.getElementById('deleteLessonId').value = id;
    document.getElementById('deleteLessonForm').submit();
}

function confirmDeleteGroupSession(button) {
    if (!deleteGroupSessionModal) return;
    const sessionId = button.getAttribute('data-session-id');
    const topic = button.getAttribute('data-topic') || 'Без теми';
    const date = button.getAttribute('data-date') || '';

    document.getElementById('deleteGroupSessionId').value = sessionId;
    const infoEl = document.getElementById('deleteGroupSessionInfo');
    if (infoEl) {
        infoEl.innerText = date ? (date + ' — ' + topic) : topic;
    }

    deleteGroupSessionModal.show();
}

function getBulkCheckboxes() {
    return Array.from(document.querySelectorAll('.js-bulk-lesson-checkbox'));
}

function updateBulkDeleteState() {
    const checkboxes = getBulkCheckboxes();
    const checked = checkboxes.filter(cb => cb.checked);
    const countEl = document.getElementById('bulkSelectedCount');
    const deleteBtn = document.getElementById('bulkDeleteBtn');

    if (countEl) {
        countEl.innerText = String(checked.length);
    }
    if (deleteBtn) {
        deleteBtn.disabled = checked.length === 0;
    }

    document.querySelectorAll('.js-bulk-select-all').forEach(master => {
        master.disabled = checkboxes.length === 0;
        master.checked = checkboxes.length > 0 && checked.length === checkboxes.length;
        master.indeterminate = checked.length > 0 && checked.length < checkboxes.length;
    });
}

function toggleSelectAllLessons(masterCheckbox) {
    const shouldCheck = Boolean(masterCheckbox.checked);
    getBulkCheckboxes().forEach(cb => {
        cb.checked = shouldCheck;
    });
    updateBulkDeleteState();
}

function selectPlannedLessons() {
    getBulkCheckboxes().forEach(cb => {
        cb.checked = cb.dataset.planned === 'true';
    });
    updateBulkDeleteState();
}

function openBulkDeleteModal() {
    if (!bulkDeleteLessonsModal) return;
    const checked = getBulkCheckboxes().filter(cb => cb.checked);
    if (checked.length === 0) return;

    const countText = document.getElementById('bulkDeleteCountText');
    if (countText) {
        countText.innerText = String(checked.length);
    }
    bulkDeleteLessonsModal.show();
}

function submitBulkDelete() {
    const form = document.getElementById('bulkDeleteForm');
    const container = document.getElementById('bulkDeleteHiddenIds');
    if (!form || !container) return;

    const checked = getBulkCheckboxes().filter(cb => cb.checked);
    if (checked.length === 0) return;

    container.innerHTML = '';
    checked.forEach(cb => {
        const input = document.createElement('input');
        input.type = 'hidden';
        input.name = 'selectedIds';
        input.value = cb.value;
        container.appendChild(input);
    });

    form.submit();
}

window.addEventListener('pageshow', updateBulkDeleteState);
document.addEventListener('DOMContentLoaded', updateBulkDeleteState);