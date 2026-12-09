function getModal(id) {
    const el = document.getElementById(id);
    return el ? bootstrap.Modal.getOrCreateInstance(el) : null;
}

function toggleMobileSidebar() {
    document.getElementById('appSidebar')?.classList.toggle('open');
    document.getElementById('sidebarBackdrop')?.classList.toggle('show');
}

/* --- Universal Delete Modal --- */
function confirmDelete(btn, actionUrl, isTeacher = false) {
    const id = btn.getAttribute('data-id');
    const recordIdInput = document.getElementById('deleteRecordId');
    const deleteForm = document.getElementById('deleteForm');
    const reassignBlock = document.getElementById('reassignBlock');
    const reassignSelect = document.getElementById('reassignTeacherId');

    if (recordIdInput) recordIdInput.value = id;
    if (deleteForm) deleteForm.action = actionUrl;

    if (reassignBlock && reassignSelect) {
        if (isTeacher) {
            reassignBlock.style.display = 'block';
            reassignSelect.required = true;
            Array.from(reassignSelect.options).forEach(opt => {
                opt.disabled = (opt.value === id);
            });
        } else {
            reassignBlock.style.display = 'none';
            reassignSelect.required = false;
        }
    }

    getModal('deleteModal')?.show();
}

function confirmDeleteUser(button) {
    const isTeacher = button.getAttribute('data-role') === 'TEACHER';
    confirmDelete(button, '/admin/user/delete', isTeacher);
}

function confirmDeleteGroup(btn) {
    confirmDelete(btn, '/admin/group/delete', false);
}

function confirmDeleteSubject(btn) {
    confirmDelete(btn, '/admin/subject/delete', false);
}

function confirmDeleteEnrollment(btn) {
    confirmDelete(btn, '/admin/enrollment/delete', false);
}

/* --- Users --- */
function openNewUserModal() {
    document.getElementById('userId').value = '';
    document.getElementById('userForm').reset();
    document.getElementById('modalTitle').innerText = 'Новий користувач';
    document.getElementById('isActive').checked = true;
    toggleFields();
    getModal('userModal')?.show();
}

function editUser(btn) {
    document.getElementById('userId').value = btn.getAttribute('data-id');
    document.getElementById('username').value = btn.getAttribute('data-username');
    document.getElementById('password').value = '';
    document.getElementById('fullName').value = btn.getAttribute('data-fullname');

    const role = btn.getAttribute('data-role');
    document.getElementById('role').value = role;
    document.getElementById('specialization').value = btn.getAttribute('data-spec') || '';
    document.getElementById('phoneNumber').value = btn.getAttribute('data-phone') || '';
    document.getElementById('isActive').checked = (btn.getAttribute('data-is-active') === 'true');

    const parentId = btn.getAttribute('data-parent-id');
    document.getElementById('parentId').value = parentId ? parentId : '';

    const childrenIdsStr = btn.getAttribute('data-children-ids');
    const childrenSelect = document.getElementById('childrenIds');
    for (let i = 0; i < childrenSelect.options.length; i++) {
        childrenSelect.options[i].selected = false;
    }
    if (childrenIdsStr && role === 'PARENT') {
        const ids = childrenIdsStr.replace('[', '').replace(']', '').split(',').map(s => s.trim());
        for (let i = 0; i < childrenSelect.options.length; i++) {
            if (ids.includes(childrenSelect.options[i].value)) {
                childrenSelect.options[i].selected = true;
            }
        }
    }

    document.getElementById('modalTitle').innerText = 'Редагування користувача';
    toggleFields();
    getModal('userModal')?.show();
}

function toggleFields() {
    const role = document.getElementById('role').value;
    document.getElementById('specBlock').style.display = (role === 'TEACHER') ? 'block' : 'none';
    document.getElementById('parentBlock').style.display = (role === 'STUDENT') ? 'block' : 'none';
    document.getElementById('childrenBlock').style.display = (role === 'PARENT') ? 'block' : 'none';
    document.getElementById('phoneBlock').style.display = (role === 'ADMIN') ? 'none' : 'block';
}

/* --- Study Groups --- */
function openNewGroupModal() {
    document.getElementById('groupId').value = '';
    document.getElementById('groupForm').reset();
    document.getElementById('groupYear').value = '2026-2027';
    document.getElementById('groupIsActive').checked = true;
    document.getElementById('groupModalTitle').innerText = 'Нова навчальна група';

    const select = document.getElementById('groupStudents');
    for (let i = 0; i < select.options.length; i++) {
        select.options[i].selected = false;
        select.options[i].style.display = '';
    }
    getModal('groupModal')?.show();
}

function editGroup(btn) {
    document.getElementById('groupId').value = btn.getAttribute('data-id');
    document.getElementById('groupName').value = btn.getAttribute('data-name');
    document.getElementById('groupType').value = btn.getAttribute('data-type');
    document.getElementById('groupYear').value = btn.getAttribute('data-year');
    document.getElementById('groupCurator').value = btn.getAttribute('data-curator-id') || '';
    document.getElementById('groupIsActive').checked = (btn.getAttribute('data-is-active') === 'true');
    document.getElementById('groupStudentFilter').value = '';

    const studentIdsStr = btn.getAttribute('data-student-ids') || '';
    const ids = studentIdsStr ? studentIdsStr.split(',').map(s => s.trim()) : [];
    const select = document.getElementById('groupStudents');
    for (let i = 0; i < select.options.length; i++) {
        select.options[i].style.display = '';
        select.options[i].selected = ids.includes(select.options[i].value);
    }

    document.getElementById('groupModalTitle').innerText = 'Редагування групи';
    getModal('groupModal')?.show();
}

function filterGroupStudents() {
    const query = document.getElementById('groupStudentFilter').value.toLowerCase();
    const select = document.getElementById('groupStudents');
    for (let i = 0; i < select.options.length; i++) {
        const text = select.options[i].text.toLowerCase();
        select.options[i].style.display = text.includes(query) ? '' : 'none';
    }
}

/* --- Subjects --- */
function openNewSubjectModal() {
    document.getElementById('subjectId').value = '';
    document.getElementById('subjectForm').reset();
    document.getElementById('subjectFormat').value = 'HYBRID';
    document.getElementById('subjectModalTitle').innerText = 'Новий предмет';
    getModal('subjectModal')?.show();
}

function editSubject(btn) {
    document.getElementById('subjectId').value = btn.getAttribute('data-id');
    document.getElementById('subjectName').value = btn.getAttribute('data-name');
    document.getElementById('subjectFormat').value = btn.getAttribute('data-format') || 'HYBRID';
    document.getElementById('subjectModalTitle').innerText = 'Редагування предмету';
    getModal('subjectModal')?.show();
}

/* --- Enrollments --- */
function toggleEnrollmentTarget() {
    const isGroup = document.getElementById('typeGroup').checked;
    document.getElementById('enGroupBlock').style.display = isGroup ? 'block' : 'none';
    document.getElementById('enStudentBlock').style.display = isGroup ? 'none' : 'block';
    document.getElementById('enGroup').required = isGroup;
    document.getElementById('enStudent').required = !isGroup;

    if (isGroup) {
        document.getElementById('enStudent').value = '';
    } else {
        document.getElementById('enGroup').value = '';
    }
}

function openNewEnrollmentModal() {
    document.getElementById('enrollmentId').value = '';
    document.getElementById('enrollmentForm').reset();
    document.getElementById('typeGroup').checked = true;
    toggleEnrollmentTarget();
    document.getElementById('enrollmentModalTitle').innerText = 'Нове призначення';
    getModal('enrollmentModal')?.show();
}

function editEnrollment(btn) {
    document.getElementById('enrollmentId').value = btn.getAttribute('data-id');
    const isGroup = btn.getAttribute('data-is-group') === 'true';

    if (isGroup) {
        document.getElementById('typeGroup').checked = true;
        toggleEnrollmentTarget();
        document.getElementById('enGroup').value = btn.getAttribute('data-group');
    } else {
        document.getElementById('typeIndividual').checked = true;
        toggleEnrollmentTarget();
        document.getElementById('enStudent').value = btn.getAttribute('data-student');
    }

    document.getElementById('enTeacher').value = btn.getAttribute('data-teacher');
    document.getElementById('enSubject').value = btn.getAttribute('data-subject');
    document.getElementById('enrollmentModalTitle').innerText = 'Змінити призначення';
    getModal('enrollmentModal')?.show();
}

/* --- Schedule --- */
function applyBellPreset(selectEl) {
    const opt = selectEl.options[selectEl.selectedIndex];
    if (!opt || !opt.value) return;

    const lessonNumInput = document.getElementById('slotLessonNumber');
    const startInput = document.getElementById('slotStartTime');
    const endInput = document.getElementById('slotEndTime');

    if (lessonNumInput) lessonNumInput.value = opt.value;
    if (startInput && opt.dataset.start) startInput.value = opt.dataset.start;
    if (endInput && opt.dataset.end) endInput.value = opt.dataset.end;
}

function openNewScheduleSlotModal(defaultDay) {
    document.getElementById('slotId').value = '';
    document.getElementById('scheduleSlotForm').reset();
    document.getElementById('slotDayOfWeek').value = defaultDay || 'MONDAY';
    document.getElementById('slotStartTime').value = '08:30';
    document.getElementById('slotEndTime').value = '09:15';

    const parityEl = document.getElementById('slotWeekParity');
    if (parityEl) parityEl.value = 'EVERY';

    const bellPreset = document.getElementById('slotBellPreset');
    if (bellPreset) bellPreset.value = '';

    document.getElementById('scheduleSlotModalTitle').innerText = 'Новий слот розкладу';
    getModal('scheduleSlotModal')?.show();
}

function editScheduleSlot(btn) {
    document.getElementById('slotId').value = btn.getAttribute('data-id');
    document.getElementById('slotEnrollmentId').value = btn.getAttribute('data-enrollment-id');
    document.getElementById('slotDayOfWeek').value = btn.getAttribute('data-day');
    document.getElementById('slotStartTime').value = btn.getAttribute('data-start');
    document.getElementById('slotEndTime').value = btn.getAttribute('data-end');
    document.getElementById('slotLessonNumber').value = btn.getAttribute('data-lesson-number') || '';
    document.getElementById('slotRoom').value = btn.getAttribute('data-room') || '';

    const parityEl = document.getElementById('slotWeekParity');
    if (parityEl) {
        parityEl.value = btn.getAttribute('data-week-parity') || 'EVERY';
    }

    const bellPreset = document.getElementById('slotBellPreset');
    if (bellPreset) bellPreset.value = '';

    document.getElementById('slotValidFrom').value = btn.getAttribute('data-valid-from') || '';
    document.getElementById('slotValidTo').value = btn.getAttribute('data-valid-to') || '';
    document.getElementById('scheduleSlotModalTitle').innerText = 'Редагування слоту розкладу';
    getModal('scheduleSlotModal')?.show();
}

function filterScheduleSlots() {
    const input = document.getElementById('scheduleSearchInput');
    if (!input) return;
    const query = input.value.toLowerCase().trim();
    document.querySelectorAll('.schedule-slot-card').forEach(card => {
        const text = card.innerText.toLowerCase();
        card.style.display = (!query || text.includes(query)) ? '' : 'none';
    });
}

/* --- Substitutions --- */
function openNewSubstitutionModal(btn) {
    document.getElementById('substitutionForm').reset();
    document.getElementById('subSingleDay').checked = true;
    toggleSubstitutionDates();

    if (btn) {
        const enId = btn.getAttribute('data-enrollment-id');
        if (enId) {
            document.getElementById('subEnrollmentId').value = enId;
        }
    }
    filterSubstituteTeachers();
    getModal('substitutionModal')?.show();
}

function filterSubstituteTeachers() {
    const enSelect = document.getElementById('subEnrollmentId');
    const selectedOption = enSelect.options[enSelect.selectedIndex];
    const origTeacherId = selectedOption ? selectedOption.getAttribute('data-teacher-id') : null;
    const subTeacherSelect = document.getElementById('subTeacherId');

    for (let i = 0; i < subTeacherSelect.options.length; i++) {
        const opt = subTeacherSelect.options[i];
        if (!opt.value) continue;
        const isSame = (origTeacherId && opt.value === origTeacherId);
        opt.disabled = isSame;
        opt.style.display = isSame ? 'none' : '';
        if (isSame && opt.selected) {
            subTeacherSelect.value = '';
        }
    }
}

function toggleSubstitutionDates() {
    const isRange = document.getElementById('subDateRange').checked;
    const endCol = document.getElementById('subEndCol');
    const endInput = document.getElementById('subEndDate');
    const startLabel = document.getElementById('subStartLabel');

    if (isRange) {
        endCol.style.display = 'block';
        endInput.required = true;
        startLabel.innerText = 'Дата початку';
    } else {
        endCol.style.display = 'none';
        endInput.required = false;
        startLabel.innerText = 'Дата заняття';
        syncSingleDayEndDate();
    }
}

function syncSingleDayEndDate() {
    const startVal = document.getElementById('subStartDate').value;
    if (!document.getElementById('subDateRange').checked || !document.getElementById('subEndDate').value) {
        document.getElementById('subEndDate').value = startVal;
    }
}

/* --- School Settings Dictionaries --- */
function openNewLessonTypeModal() {
    document.getElementById('ltId').value = '';
    document.getElementById('lessonTypeForm').reset();
    document.getElementById('ltWeight').value = '1.0';
    document.getElementById('ltActive').checked = true;
    document.getElementById('ltSummary').checked = false;
    document.getElementById('lessonTypeModalTitle').innerText = 'Новий вид заняття';
    getModal('lessonTypeModal')?.show();
}

function editLessonType(btn) {
    document.getElementById('ltId').value = btn.getAttribute('data-id');
    document.getElementById('ltName').value = btn.getAttribute('data-name');
    document.getElementById('ltShortName').value = btn.getAttribute('data-short-name');
    document.getElementById('ltColor').value = btn.getAttribute('data-color') || 'primary';
    document.getElementById('ltIcon').value = btn.getAttribute('data-icon') || 'fa-book-open';
    document.getElementById('ltWeight').value = btn.getAttribute('data-weight') || '1.0';
    document.getElementById('ltSummary').checked = (btn.getAttribute('data-summary') === 'true');
    document.getElementById('ltActive').checked = (btn.getAttribute('data-active') === 'true');
    document.getElementById('lessonTypeModalTitle').innerText = 'Редагування виду заняття';
    getModal('lessonTypeModal')?.show();
}

function openNewGroupTypeModal() {
    document.getElementById('gtId').value = '';
    document.getElementById('groupTypeForm').reset();
    document.getElementById('gtActive').checked = true;
    document.getElementById('groupTypeModalTitle').innerText = 'Новий тип навчальної групи';
    getModal('groupTypeModal')?.show();
}

function editGroupType(btn) {
    document.getElementById('gtId').value = btn.getAttribute('data-id');
    document.getElementById('gtName').value = btn.getAttribute('data-name');
    document.getElementById('gtColor').value = btn.getAttribute('data-color') || 'primary';
    document.getElementById('gtIcon').value = btn.getAttribute('data-icon') || 'fa-school';
    document.getElementById('gtActive').checked = (btn.getAttribute('data-active') === 'true');
    document.getElementById('groupTypeModalTitle').innerText = 'Редагування типу групи';
    getModal('groupTypeModal')?.show();
}

function editBell(btn) {
    document.getElementById('bellId').value = btn.getAttribute('data-id');
    document.getElementById('bellLessonNumber').value = btn.getAttribute('data-lesson-number') || '';
    document.getElementById('bellStartTime').value = (btn.getAttribute('data-start') || '').substring(0, 5);
    document.getElementById('bellEndTime').value = (btn.getAttribute('data-end') || '').substring(0, 5);
    document.getElementById('bellShiftName').value = btn.getAttribute('data-shift') || '';
    getModal('bellModal')?.show();
}

/* ==========================================================================
   Schedule Workspace Module (Admin Dashboard)
   ========================================================================== */
(function () {
    if (window.ScheduleWorkspace) return;

    const DAY_LABELS = {
        MONDAY: { full: 'Понеділок', short: 'Пн', jsDay: 1 },
        TUESDAY: { full: 'Вівторок', short: 'Вт', jsDay: 2 },
        WEDNESDAY: { full: 'Середа', short: 'Ср', jsDay: 3 },
        THURSDAY: { full: 'Четвер', short: 'Чт', jsDay: 4 },
        FRIDAY: { full: "П'ятниця", short: 'Пт', jsDay: 5 },
        SATURDAY: { full: 'Субота', short: 'Сб', jsDay: 6 },
        SUNDAY: { full: 'Неділя', short: 'Нд', jsDay: 0 }
    };

    const state = {
        slots: [],
        bells: [],
        enrollments: [],
        perspective: 'target', // 'target' | 'teacher' | 'room'
        selectedEntity: 'ALL',
        parityFilter: 'ALL',   // 'ALL' | 'NUMERATOR' | 'DENOMINATOR'
        searchQuery: '',
        viewMode: 'matrix',    // 'matrix' | 'list'
        semesterStart: '',
        semesterEnd: '',
        hasQuickAdded: false,
        courseListFilter: 'ALL', // 'CONTEXT' | 'ALL' | 'UNSCHEDULED' | 'GROUP' | 'INDIVIDUAL'
        courseHighlightIndex: -1,
        previousEnrollmentId: ''
    };

    function escapeHtml(str) {
        if (!str) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function formatTime(t) {
        if (!t) return '';
        return String(t).substring(0, 5);
    }

    function timeToMinutes(t) {
        if (!t) return null;
        const parts = String(t).substring(0, 5).split(':');
        if (parts.length < 2) return null;
        return parseInt(parts[0], 10) * 60 + parseInt(parts[1], 10);
    }

    function readStores() {
        const root = document.getElementById('scheduleWorkspaceRoot');
        if (!root) return false;

        state.semesterStart = root.getAttribute('data-semester-start') || '';
        state.semesterEnd = root.getAttribute('data-semester-end') || '';

        state.slots = Array.from(document.querySelectorAll('#scheduleSlotsStore .js-slot-item')).map(el => ({
            id: parseInt(el.getAttribute('data-id'), 10),
            enrollmentId: el.getAttribute('data-enrollment-id') || '',
            targetName: el.getAttribute('data-target-name') || '',
            isGroup: el.getAttribute('data-is-group') === 'true',
            groupId: el.getAttribute('data-group-id') || '',
            studentId: el.getAttribute('data-student-id') || '',
            subjectName: el.getAttribute('data-subject-name') || '',
            teacherId: el.getAttribute('data-teacher-id') || '',
            teacherName: el.getAttribute('data-teacher-name') || '',
            dayOfWeek: el.getAttribute('data-day') || 'MONDAY',
            startTime: formatTime(el.getAttribute('data-start')),
            endTime: formatTime(el.getAttribute('data-end')),
            lessonNumber: el.getAttribute('data-lesson-number') ? parseInt(el.getAttribute('data-lesson-number'), 10) : null,
            room: el.getAttribute('data-room') || '',
            parity: el.getAttribute('data-parity') || 'EVERY',
            validFrom: el.getAttribute('data-valid-from') || '',
            validTo: el.getAttribute('data-valid-to') || ''
        }));

        state.bells = Array.from(document.querySelectorAll('#scheduleBellsStore .js-bell-item')).map(el => ({
            lessonNumber: parseInt(el.getAttribute('data-number'), 10),
            startTime: formatTime(el.getAttribute('data-start')),
            endTime: formatTime(el.getAttribute('data-end')),
            shiftName: el.getAttribute('data-shift') || ''
        })).sort((a, b) => a.lessonNumber - b.lessonNumber);

        state.enrollments = Array.from(document.querySelectorAll('#scheduleEnrollmentsStore .js-enrollment-item')).map(el => ({
            id: el.getAttribute('data-id') || '',
            targetName: el.getAttribute('data-target-name') || '',
            isGroup: el.getAttribute('data-is-group') === 'true',
            groupId: el.getAttribute('data-group-id') || '',
            studentId: el.getAttribute('data-student-id') || '',
            subjectName: el.getAttribute('data-subject-name') || '',
            teacherId: el.getAttribute('data-teacher-id') || '',
            teacherName: el.getAttribute('data-teacher-name') || '',
            slotCount: parseInt(el.getAttribute('data-slot-count') || '0', 10)
        }));

        return true;
    }

    function renderUrlBanner() {
        const banner = document.getElementById('scheduleStatusBanner');
        if (!banner) return;
        const params = new URLSearchParams(window.location.search);
        const err = params.get('error');
        const saved = params.get('saved');

        const errorMessages = {
            conflict_teacher: 'Конфлікт розкладу: обраний викладач уже проводить інший урок у цей час.',
            conflict_room: 'Конфлікт розкладу: вказаний кабінет уже зайнятий у цей час.',
            conflict_group: 'Конфлікт розкладу: у цього класу або групи вже є інший урок у цей час.',
            conflict_student: 'Конфлікт розкладу: в одного з учнів уже призначено інший урок у цей час.',
            invalid_slot: 'Некоректний час уроку: час завершення має бути пізніше за час початку.',
            not_found: 'Обраний курс або слот розкладу не знайдено.'
        };

        const savedMessages = {
            schedule: 'Слот розкладу успішно збережено.',
            schedule_duplicated: 'Слот розкладу успішно продубльовано.',
            schedule_split: 'Режим чергування тижнів для слоту оновлено.'
        };

        if (err && errorMessages[err]) {
            banner.className = 'alert alert-danger d-flex align-items-center justify-content-between py-2 px-3 rounded-3 mb-3 small';
            banner.innerHTML = '<span><i class="fas fa-exclamation-triangle me-2"></i>' + escapeHtml(errorMessages[err]) + '</span>'
                + '<button type="button" class="btn-close btn-sm" onclick="this.parentElement.classList.add(\'d-none\')"></button>';
        } else if (saved && savedMessages[saved]) {
            banner.className = 'alert alert-success d-flex align-items-center justify-content-between py-2 px-3 rounded-3 mb-3 small';
            banner.innerHTML = '<span><i class="fas fa-check-circle me-2"></i>' + escapeHtml(savedMessages[saved]) + '</span>'
                + '<button type="button" class="btn-close btn-sm" onclick="this.parentElement.classList.add(\'d-none\')"></button>';
        } else {
            banner.classList.add('d-none');
        }
    }

    function populateEntitySelect(preserveSelection) {
        const select = document.getElementById('schEntitySelect');
        if (!select) return;

        const prevValue = preserveSelection ? select.value : null;
        let html = '';

        if (state.perspective === 'target') {
            const groups = new Map();
            const students = new Map();

            state.enrollments.forEach(en => {
                if (en.isGroup) {
                    groups.set('GROUP:' + en.targetName, en.targetName);
                } else {
                    students.set('STUDENT:' + en.targetName, en.targetName);
                }
            });
            state.slots.forEach(s => {
                if (s.isGroup) {
                    groups.set('GROUP:' + s.targetName, s.targetName);
                } else if (s.targetName) {
                    students.set('STUDENT:' + s.targetName, s.targetName);
                }
            });

            html += '<option value="ALL">Усі класи та учні (зведений)</option>';

            if (groups.size > 0) {
                html += '<optgroup label="Класи та навчальні групи">';
                Array.from(groups.entries())
                    .sort((a, b) => a[1].localeCompare(b[1], 'uk'))
                    .forEach(([val, label]) => {
                        html += '<option value="' + escapeHtml(val) + '">' + escapeHtml(label) + '</option>';
                    });
                html += '</optgroup>';
            }

            if (students.size > 0) {
                html += '<optgroup label="Індивідуальні учні">';
                Array.from(students.entries())
                    .sort((a, b) => a[1].localeCompare(b[1], 'uk'))
                    .forEach(([val, label]) => {
                        html += '<option value="' + escapeHtml(val) + '">' + escapeHtml(label) + '</option>';
                    });
                html += '</optgroup>';
            }

            select.innerHTML = html;

            if (prevValue && Array.from(select.options).some(o => o.value === prevValue)) {
                select.value = prevValue;
            } else if (groups.size > 0) {
                const firstGroupKey = Array.from(groups.keys()).sort((a, b) => a.localeCompare(b, 'uk'))[0];
                select.value = firstGroupKey;
            } else {
                select.value = 'ALL';
            }
        } else if (state.perspective === 'teacher') {
            const teachers = new Map();
            state.enrollments.forEach(en => {
                if (en.teacherId && en.teacherName) {
                    teachers.set(String(en.teacherId), en.teacherName);
                }
            });
            state.slots.forEach(s => {
                if (s.teacherId && s.teacherName) {
                    teachers.set(String(s.teacherId), s.teacherName);
                }
            });

            html += '<option value="ALL">Усі викладачі (зведений)</option>';
            Array.from(teachers.entries())
                .sort((a, b) => a[1].localeCompare(b[1], 'uk'))
                .forEach(([id, name]) => {
                    html += '<option value="' + escapeHtml(id) + '">' + escapeHtml(name) + '</option>';
                });

            select.innerHTML = html;
            if (prevValue && Array.from(select.options).some(o => o.value === prevValue)) {
                select.value = prevValue;
            } else if (teachers.size > 0) {
                select.value = Array.from(teachers.entries()).sort((a, b) => a[1].localeCompare(b[1], 'uk'))[0][0];
            } else {
                select.value = 'ALL';
            }
        } else if (state.perspective === 'room') {
            const rooms = new Set();
            state.slots.forEach(s => {
                if (s.room && s.room.trim()) {
                    rooms.add(s.room.trim());
                }
            });

            html += '<option value="ALL">Усі кабінети</option>';
            Array.from(rooms)
                .sort((a, b) => a.localeCompare(b, 'uk'))
                .forEach(r => {
                    html += '<option value="' + escapeHtml(r) + '">Кабінет ' + escapeHtml(r) + '</option>';
                });

            select.innerHTML = html;
            if (prevValue && Array.from(select.options).some(o => o.value === prevValue)) {
                select.value = prevValue;
            } else if (rooms.size > 0) {
                select.value = Array.from(rooms).sort((a, b) => a.localeCompare(b, 'uk'))[0];
            } else {
                select.value = 'ALL';
            }
        }

        state.selectedEntity = select.value;
    }

    function getFilteredSlots() {
        const q = state.searchQuery.trim().toLowerCase();
        return state.slots.filter(slot => {
            if (state.selectedEntity !== 'ALL') {
                if (state.perspective === 'target') {
                    const key = (slot.isGroup ? 'GROUP:' : 'STUDENT:') + slot.targetName;
                    if (key !== state.selectedEntity) return false;
                } else if (state.perspective === 'teacher') {
                    if (String(slot.teacherId) !== state.selectedEntity) return false;
                } else if (state.perspective === 'room') {
                    if ((slot.room || '').trim() !== state.selectedEntity) return false;
                }
            }

            if (state.parityFilter !== 'ALL') {
                if (slot.parity !== 'EVERY' && slot.parity !== state.parityFilter) {
                    return false;
                }
            }

            if (q) {
                const hay = (slot.targetName + ' ' + slot.subjectName + ' ' + slot.teacherName + ' ' + slot.room).toLowerCase();
                if (!hay.includes(q)) return false;
            }

            return true;
        });
    }

    function hasCustomDates(slot) {
        if (!slot.validFrom && !slot.validTo) return false;
        return slot.validFrom !== state.semesterStart || slot.validTo !== state.semesterEnd;
    }

    function buildSlotCardHtml(slot, options) {
        const opts = options || {};
        const parityClass = slot.parity === 'NUMERATOR'
            ? 'parity-numerator'
            : (slot.parity === 'DENOMINATOR' ? 'parity-denominator' : '');
        const layoutClass = opts.fullCell
            ? 'sch-slot-card-full'
            : (opts.halfCell ? 'sch-half-slot' : '');

        let parityBadge = '';
        if (slot.parity === 'NUMERATOR') {
            parityBadge = '<span class="sch-parity-tag num">Чисельник</span>';
        } else if (slot.parity === 'DENOMINATOR') {
            parityBadge = '<span class="sch-parity-tag den">Знаменник</span>';
        }

        const showTarget = !(state.perspective === 'target' && state.selectedEntity !== 'ALL');
        const showTeacher = !(state.perspective === 'teacher' && state.selectedEntity !== 'ALL');

        let contextLines = '';
        if (showTarget) {
            const icon = slot.isGroup ? 'fa-users' : 'fa-user-graduate';
            contextLines += '<div class="text-truncate fw-semibold text-dark"><i class="fas ' + icon + ' me-1 text-muted"></i>'
                + escapeHtml(slot.targetName) + '</div>';
        }
        if (showTeacher) {
            contextLines += '<div class="text-truncate text-muted"><i class="fas fa-chalkboard-teacher me-1"></i>'
                + escapeHtml(slot.teacherName) + '</div>';
        }

        const roomBadge = slot.room
            ? '<span class="sch-room-pill">каб. ' + escapeHtml(slot.room) + '</span>'
            : '';

        const timeHint = (!slot.lessonNumber || state.viewMode === 'list')
            ? '<span class="text-muted tabular-nums sch-time-hint">' + escapeHtml(slot.startTime) + '–' + escapeHtml(slot.endTime) + '</span>'
            : '';

        const customDateHtml = hasCustomDates(slot)
            ? '<div class="mt-1 text-muted sch-custom-date-hint"><i class="fas fa-calendar-alt me-1"></i>'
              + escapeHtml((slot.validFrom || '...') + ' — ' + (slot.validTo || '...')) + '</div>'
            : '';

        const quickAddActionBtn = opts.fullCell && opts.dayCode
            ? '<button type="button" class="sch-act-btn" title="Додати ще урок у цей час" '
              + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + opts.dayCode + '\', ' + (opts.lessonNumber || 'null') + ', \'' + (opts.startTime || '') + '\', \'' + (opts.endTime || '') + '\', \'EVERY\')">'
              + '<i class="fas fa-plus"></i></button>'
            : '';

        return '<div class="sch-slot-card ' + parityClass + ' ' + layoutClass + '">'
            + '<div class="sch-slot-meta">'
            + '  <div class="d-flex align-items-center gap-1 flex-wrap">' + parityBadge + timeHint + '</div>'
            + '  <div class="sch-slot-actions">'
            +      quickAddActionBtn
            + '    <button type="button" class="sch-act-btn" title="Копіювати на інший день" onclick="ScheduleWorkspace.duplicateSlot(' + slot.id + ')"><i class="fas fa-copy"></i></button>'
            + '    <button type="button" class="sch-act-btn" title="Редагувати" onclick="ScheduleWorkspace.openEditModal(' + slot.id + ')"><i class="fas fa-pen"></i></button>'
            + '    <button type="button" class="sch-act-btn danger" title="Видалити" onclick="ScheduleWorkspace.deleteSlot(' + slot.id + ')"><i class="fas fa-trash-alt"></i></button>'
            + '  </div>'
            + '</div>'
            + '<div class="sch-slot-subject">' + escapeHtml(slot.subjectName) + '</div>'
            + '<div class="sch-slot-subline">'
            + '  <div class="overflow-hidden">' + contextLines + '</div>'
            + '  <div>' + roomBadge + '</div>'
            + '</div>'
            + customDateHtml
            + '</div>';
    }

    function renderMatrix() {
        const container = document.getElementById('schMatrixContainer');
        if (!container) return;

        const filtered = getFilteredSlots();
        const todayJsDay = new Date().getDay();

        const visibleDays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];
        if (filtered.some(s => s.dayOfWeek === 'SATURDAY')) {
            visibleDays.push('SATURDAY');
        }
        if (filtered.some(s => s.dayOfWeek === 'SUNDAY')) {
            visibleDays.push('SUNDAY');
        }

        const rowMap = new Map();
        if (state.bells.length > 0) {
            state.bells.forEach(b => {
                rowMap.set(b.lessonNumber, {
                    lessonNumber: b.lessonNumber,
                    startTime: b.startTime,
                    endTime: b.endTime,
                    label: b.lessonNumber + ' урок'
                });
            });
        } else {
            for (let i = 1; i <= 7; i++) {
                rowMap.set(i, {
                    lessonNumber: i,
                    startTime: '',
                    endTime: '',
                    label: i + ' урок'
                });
            }
        }

        let hasUnnumberedSlots = false;
        filtered.forEach(s => {
            if (s.lessonNumber != null && !Number.isNaN(s.lessonNumber)) {
                if (!rowMap.has(s.lessonNumber)) {
                    rowMap.set(s.lessonNumber, {
                        lessonNumber: s.lessonNumber,
                        startTime: s.startTime,
                        endTime: s.endTime,
                        label: s.lessonNumber + ' урок'
                    });
                }
            } else {
                hasUnnumberedSlots = true;
            }
        });

        const rows = Array.from(rowMap.values()).sort((a, b) => a.lessonNumber - b.lessonNumber);
        if (hasUnnumberedSlots) {
            rows.push({
                lessonNumber: null,
                startTime: '',
                endTime: '',
                label: 'Поза сіткою'
            });
        }

        let html = '<table class="sch-matrix-table"><thead><tr>'
            + '<th class="sch-col-bell">Урок / Час</th>';

        visibleDays.forEach(dayCode => {
            const info = DAY_LABELS[dayCode];
            const isToday = info.jsDay === todayJsDay;
            html += '<th class="' + (isToday ? 'sch-today-col' : '') + '">'
                + escapeHtml(info.full)
                + (isToday ? ' <span class="badge bg-primary ms-1 sch-today-badge">Сьогодні</span>' : '')
                + '</th>';
        });
        html += '</tr></thead><tbody>';

        rows.forEach(row => {
            html += '<tr>';
            html += '<td class="sch-bell-cell">'
                + '<div class="sch-bell-num">' + escapeHtml(row.label) + '</div>'
                + (row.startTime && row.endTime
                    ? '<div class="sch-bell-time">' + escapeHtml(row.startTime + ' – ' + row.endTime) + '</div>'
                    : '<div class="sch-bell-time">Індивід. час</div>')
                + '</td>';

            visibleDays.forEach(dayCode => {
                const info = DAY_LABELS[dayCode];
                const isToday = info.jsDay === todayJsDay;
                const cellSlots = filtered.filter(s =>
                    s.dayOfWeek === dayCode &&
                    (row.lessonNumber === null ? s.lessonNumber == null : s.lessonNumber === row.lessonNumber)
                ).sort((a, b) => a.startTime.localeCompare(b.startTime));

                html += '<td class="' + (isToday ? 'sch-today-cell' : '') + '"><div class="sch-cell-inner">';

                if (cellSlots.length === 0) {
                    html += '<button type="button" class="sch-empty-cell-btn" '
                        + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'EVERY\')">'
                        + '<i class="fas fa-plus fa-sm"></i><span>Додати</span></button>';
                } else if (cellSlots.length === 1 && cellSlots[0].parity === 'EVERY') {
                    html += buildSlotCardHtml(cellSlots[0], {
                        fullCell: true,
                        dayCode: dayCode,
                        lessonNumber: row.lessonNumber,
                        startTime: row.startTime,
                        endTime: row.endTime
                    });
                } else {
                    const numSlots = cellSlots.filter(s => s.parity === 'NUMERATOR');
                    const denSlots = cellSlots.filter(s => s.parity === 'DENOMINATOR');
                    const everySlots = cellSlots.filter(s => s.parity === 'EVERY');

                    if (everySlots.length === 0 && (numSlots.length > 0 || denSlots.length > 0) && state.selectedEntity !== 'ALL' && state.parityFilter === 'ALL') {
                        if (numSlots.length > 0) {
                            numSlots.forEach(s => { html += buildSlotCardHtml(s, { halfCell: numSlots.length === 1 }); });
                        } else {
                            html += '<button type="button" class="sch-half-add-btn" '
                                + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'NUMERATOR\')">'
                                + '+ Додати на Чисельник</button>';
                        }

                        html += '<div class="sch-parity-divider"></div>';

                        if (denSlots.length > 0) {
                            denSlots.forEach(s => { html += buildSlotCardHtml(s, { halfCell: denSlots.length === 1 }); });
                        } else {
                            html += '<button type="button" class="sch-half-add-btn" '
                                + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'DENOMINATOR\')">'
                                + '+ Додати на Знаменник</button>';
                        }
                    } else {
                        cellSlots.forEach(s => {
                            html += buildSlotCardHtml(s);
                        });
                        html += '<button type="button" class="sch-cell-quick-add" '
                            + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'EVERY\')">'
                            + '+ Додати ще</button>';
                    }
                }

                html += '</div></td>';
            });

            html += '</tr>';
        });

        html += '</tbody></table>';
        container.innerHTML = html;
    }

    function renderList() {
        const container = document.getElementById('schListContainer');
        if (!container) return;

        const filtered = getFilteredSlots();
        const visibleDays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];
        if (filtered.some(s => s.dayOfWeek === 'SATURDAY')) {
            visibleDays.push('SATURDAY');
        }
        if (filtered.some(s => s.dayOfWeek === 'SUNDAY')) {
            visibleDays.push('SUNDAY');
        }

        let html = '';
        visibleDays.forEach(dayCode => {
            const info = DAY_LABELS[dayCode];
            const daySlots = filtered
                .filter(s => s.dayOfWeek === dayCode)
                .sort((a, b) => (a.lessonNumber || 99) - (b.lessonNumber || 99) || a.startTime.localeCompare(b.startTime));

            html += '<div class="col-12 col-md-6 col-xl">'
                + '<div class="sch-toolbar-card p-3 h-100">'
                + '<div class="d-flex justify-content-between align-items-center mb-2 pb-2 border-bottom">'
                + '<span class="fw-bold text-dark">' + escapeHtml(info.full) + '</span>'
                + '<button type="button" class="btn btn-sm btn-light rounded-circle text-primary" '
                + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', null, \'\', \'\', \'EVERY\')" title="Додати урок">'
                + '<i class="fas fa-plus fa-xs"></i></button>'
                + '</div>';

            if (daySlots.length === 0) {
                html += '<div class="text-center text-muted small py-4">Немає занять</div>';
            } else {
                daySlots.forEach(s => {
                    html += buildSlotCardHtml(s);
                });
            }

            html += '</div></div>';
        });

        container.innerHTML = html;
    }

    function render() {
        const matrixEl = document.getElementById('schMatrixContainer');
        const listEl = document.getElementById('schListContainer');
        if (!matrixEl || !listEl) return;

        if (state.viewMode === 'matrix') {
            matrixEl.classList.remove('d-none');
            listEl.classList.add('d-none');
            renderMatrix();
        } else {
            matrixEl.classList.add('d-none');
            listEl.classList.remove('d-none');
            renderList();
        }
    }

    function renderModalBellPills() {
        const container = document.getElementById('schModalBellPills');
        if (!container) return;

        if (state.bells.length === 0) {
            container.innerHTML = '<span class="small text-muted">Розклад дзвінків порожній — вкажіть час вручну нижче.</span>';
            document.getElementById('schManualTimeFields')?.classList.remove('d-none');
            return;
        }

        container.innerHTML = state.bells.map(b =>
            '<button type="button" class="sch-bell-pill" data-lesson="' + b.lessonNumber + '" '
            + 'data-start="' + escapeHtml(b.startTime) + '" data-end="' + escapeHtml(b.endTime) + '" '
            + 'onclick="ScheduleWorkspace.selectModalBell(' + b.lessonNumber + ', \'' + escapeHtml(b.startTime) + '\', \'' + escapeHtml(b.endTime) + '\')">'
            + '<span class="b-num">' + b.lessonNumber + ' урок</span>'
            + '<span class="b-time">' + escapeHtml(b.startTime) + '</span>'
            + '</button>'
        ).join('');
    }

    function syncBellPillHighlight() {
        const currentNum = document.getElementById('slotLessonNumber')?.value || '';
        const currentStart = document.getElementById('slotStartTime')?.value || '';
        const currentEnd = document.getElementById('slotEndTime')?.value || '';

        document.querySelectorAll('#schModalBellPills .sch-bell-pill').forEach(btn => {
            const match = btn.getAttribute('data-lesson') === String(currentNum)
                && btn.getAttribute('data-start') === currentStart
                && btn.getAttribute('data-end') === currentEnd;
            btn.classList.toggle('active', match);
        });

        const summary = document.getElementById('schSelectedTimeSummary');
        if (summary) {
            const numText = currentNum ? currentNum + ' урок · ' : '';
            summary.textContent = numText + (currentStart || '--:--') + ' — ' + (currentEnd || '--:--');
        }
    }

    function hasActiveCourseContext() {
        return state.selectedEntity !== 'ALL' && (state.perspective === 'target' || state.perspective === 'teacher');
    }

    function isEnrollmentMatchingCurrentFilter(en) {
        if (state.selectedEntity === 'ALL') return false;
        if (state.perspective === 'target') {
            return ((en.isGroup ? 'GROUP:' : 'STUDENT:') + en.targetName) === state.selectedEntity;
        }
        if (state.perspective === 'teacher') {
            return String(en.teacherId) === state.selectedEntity;
        }
        return false;
    }

    function getCourseAvailability(en) {
        const editId = document.getElementById('slotId')?.value;
        const day = document.getElementById('slotDayOfWeek')?.value || 'MONDAY';
        const startStr = document.getElementById('slotStartTime')?.value || '';
        const endStr = document.getElementById('slotEndTime')?.value || '';
        const parity = document.getElementById('slotWeekParity')?.value || 'EVERY';
        const validFrom = document.getElementById('slotValidFrom')?.value || '0000-01-01';
        const validTo = document.getElementById('slotValidTo')?.value || '9999-12-31';

        const startMin = timeToMinutes(startStr);
        const endMin = timeToMinutes(endStr);
        if (startMin === null || endMin === null || endMin <= startMin) {
            return { isBusy: false, label: 'Вільний', detail: '' };
        }

        let teacherBusySlot = null;
        let targetBusySlot = null;

        for (let i = 0; i < state.slots.length; i++) {
            const other = state.slots[i];
            if (editId && String(other.id) === String(editId)) continue;
            if (other.dayOfWeek !== day) continue;

            const oStart = timeToMinutes(other.startTime);
            const oEnd = timeToMinutes(other.endTime);
            if (oStart === null || oEnd === null) continue;
            if (!(startMin < oEnd && endMin > oStart)) continue;

            const parityOverlap = parity === 'EVERY' || other.parity === 'EVERY' || parity === other.parity;
            if (!parityOverlap) continue;

            const oFrom = other.validFrom || '0000-01-01';
            const oTo = other.validTo || '9999-12-31';
            if (!(validFrom <= oTo && oFrom <= validTo)) continue;

            if (!teacherBusySlot && en.teacherId && other.teacherId && String(en.teacherId) === String(other.teacherId)) {
                teacherBusySlot = other;
            }
            if (!targetBusySlot && en.targetName === other.targetName) {
                targetBusySlot = other;
            }
            if (teacherBusySlot && targetBusySlot) break;
        }

        if (teacherBusySlot && targetBusySlot) {
            return {
                isBusy: true,
                label: 'Вчитель і клас зайняті',
                detail: 'У цей час уже стоїть «' + targetBusySlot.subjectName + '»'
            };
        }
        if (teacherBusySlot) {
            return {
                isBusy: true,
                label: 'Вчитель зайнятий',
                detail: 'веде «' + teacherBusySlot.subjectName + '» (' + teacherBusySlot.targetName + ')'
            };
        }
        if (targetBusySlot) {
            return {
                isBusy: true,
                label: 'Клас зайнятий',
                detail: 'у цей час «' + targetBusySlot.subjectName + '»'
            };
        }
        return { isBusy: false, label: 'Вільний', detail: '' };
    }

    function syncCourseFilterBar() {
        const ctxBtn = document.getElementById('schCfContextBtn');
        if (ctxBtn) {
            if (hasActiveCourseContext()) {
                ctxBtn.classList.remove('d-none');
                if (state.perspective === 'target') {
                    const label = state.selectedEntity.replace(/^(GROUP:|STUDENT:)/, '');
                    ctxBtn.textContent = label;
                } else {
                    const selOpt = document.querySelector('#schEntitySelect option:checked');
                    ctxBtn.textContent = selOpt ? selOpt.textContent : 'Обраний викладач';
                }
            } else {
                ctxBtn.classList.add('d-none');
                if (state.courseListFilter === 'CONTEXT') {
                    state.courseListFilter = 'ALL';
                }
            }
        }

        document.querySelectorAll('#schCourseFilterBar .sch-cf-chip').forEach(btn => {
            btn.classList.toggle('active', btn.getAttribute('data-cfilter') === state.courseListFilter);
        });
    }

    function renderCourseDropdownList(filterText) {
        const listEl = document.getElementById('schCourseOptionsList');
        if (!listEl) return;

        syncCourseFilterBar();

        const q = (filterText || '').trim().toLowerCase();
        const selectedId = document.getElementById('slotEnrollmentId')?.value || '';

        const clearBtn = document.getElementById('schCourseClearBtn');
        if (clearBtn) {
            clearBtn.classList.toggle('d-none', q.length === 0);
        }

        const enriched = state.enrollments.map(en => ({
            en: en,
            matchesContext: isEnrollmentMatchingCurrentFilter(en),
            availability: getCourseAvailability(en)
        }));

        enriched.sort((a, b) => {
            if (a.matchesContext !== b.matchesContext) return a.matchesContext ? -1 : 1;
            if (a.availability.isBusy !== b.availability.isBusy) return a.availability.isBusy ? 1 : -1;
            if (a.en.slotCount !== b.en.slotCount) return a.en.slotCount - b.en.slotCount;
            return a.en.targetName.localeCompare(b.en.targetName, 'uk')
                || a.en.subjectName.localeCompare(b.en.subjectName, 'uk');
        });

        let fallbackNotice = '';
        let filtered = enriched.filter(item => {
            const en = item.en;
            if (q) {
                const hay = (en.targetName + ' ' + en.subjectName + ' ' + en.teacherName).toLowerCase();
                if (!hay.includes(q)) return false;
            }
            if (state.courseListFilter === 'CONTEXT') {
                return item.matchesContext;
            }
            if (state.courseListFilter === 'UNSCHEDULED') {
                return en.slotCount === 0;
            }
            if (state.courseListFilter === 'GROUP') {
                return en.isGroup;
            }
            if (state.courseListFilter === 'INDIVIDUAL') {
                return !en.isGroup;
            }
            return true;
        });

        if (filtered.length === 0 && q && state.courseListFilter !== 'ALL') {
            filtered = enriched.filter(item => {
                const hay = (item.en.targetName + ' ' + item.en.subjectName + ' ' + item.en.teacherName).toLowerCase();
                return hay.includes(q);
            });
            if (filtered.length > 0) {
                fallbackNotice = '<div class="px-3 py-1 bg-light border-bottom text-muted small">'
                    + 'Показано результати з усього навчального плану'
                    + '</div>';
            }
        }

        if (filtered.length === 0) {
            state.courseHighlightIndex = -1;
            listEl.innerHTML = '<div class="p-4 text-center text-muted small">'
                + '<div class="fw-semibold mb-1">Курсів за обраним фільтром не знайдено</div>'
                + '<button type="button" class="btn btn-sm btn-link p-0 text-decoration-none" '
                + 'onclick="ScheduleWorkspace.setCourseListFilter(\'ALL\'); ScheduleWorkspace.clearCourseSearch();">Показати всі курси</button>'
                + '</div>';
            return;
        }

        if (state.courseHighlightIndex >= filtered.length) {
            state.courseHighlightIndex = 0;
        }

        listEl.innerHTML = fallbackNotice + filtered.map((item, idx) => {
            const en = item.en;
            const av = item.availability;
            const isSel = String(en.id) === String(selectedId);
            const isHl = idx === state.courseHighlightIndex;
            const icon = en.isGroup ? 'fa-users text-primary' : 'fa-user-graduate text-info';
            const countLabel = en.slotCount > 0 ? en.slotCount + ' сл.' : 'ще немає в розкладі';
            const statusClass = av.isBusy ? 'busy' : 'free';

            return '<div class="sch-course-option ' + (isSel ? 'selected ' : '') + (isHl ? 'highlighted ' : '') + (av.isBusy ? 'is-busy' : '') + '" '
                + 'data-en-id="' + escapeHtml(en.id) + '" '
                + 'onclick="ScheduleWorkspace.selectCourse(\'' + escapeHtml(en.id) + '\', false, true)">'
                + '<div class="d-flex justify-content-between align-items-start gap-2">'
                + '  <div class="overflow-hidden">'
                + '    <div class="fw-bold text-dark small text-truncate">'
                + '      <i class="fas ' + icon + ' me-1"></i>'
                +        escapeHtml(en.subjectName) + ' &mdash; <span class="text-primary">' + escapeHtml(en.targetName) + '</span>'
                + '    </div>'
                + '    <div class="text-muted sch-course-option-meta text-truncate">'
                + '      Викладач: <span class="fw-semibold text-secondary">' + escapeHtml(en.teacherName) + '</span>'
                +        (av.detail ? ' &middot; <span class="text-warning-emphasis">' + escapeHtml(av.detail) + '</span>' : '')
                + '    </div>'
                + '  </div>'
                + '  <div class="d-flex flex-column align-items-end gap-1 flex-shrink-0">'
                + '    <span class="sch-course-status-pill ' + statusClass + '">' + escapeHtml(av.label) + '</span>'
                + '    <span class="text-muted" style="font-size: 0.68rem;">' + escapeHtml(countLabel) + '</span>'
                + '  </div>'
                + '</div>'
                + '</div>';
        }).join('');
    }

    function updateSelectedCourseCard(en) {
        const card = document.getElementById('schSelectedCourseCard');
        const searchWrap = document.getElementById('schCourseSearchWrap');
        const badge = document.getElementById('slotSelectedCourseBadge');
        if (!card || !searchWrap) return;

        if (!en) {
            card.classList.add('d-none');
            searchWrap.classList.remove('d-none');
            if (badge) badge.textContent = '';
            return;
        }

        document.getElementById('schSelectedCourseSubject').textContent = en.subjectName;
        document.getElementById('schSelectedCourseTarget').textContent = en.targetName;
        document.getElementById('schSelectedCourseTeacher').textContent = en.teacherName;
        document.getElementById('schSelectedCourseSlotsPill').textContent = en.slotCount + ' сл.';

        const iconWrap = document.getElementById('schSelectedCourseIconWrap');
        if (iconWrap) {
            iconWrap.className = en.isGroup
                ? 'sch-course-avatar bg-primary bg-opacity-10 text-primary'
                : 'sch-course-avatar bg-info bg-opacity-10 text-info';
            iconWrap.innerHTML = en.isGroup
                ? '<i class="fas fa-users"></i>'
                : '<i class="fas fa-user-graduate"></i>';
        }

        if (badge) {
            badge.textContent = en.isGroup ? 'Груповий курс' : 'Індивідуальний';
        }

        card.classList.remove('d-none');
        searchWrap.classList.add('d-none');
    }

    function updateSemesterLabel() {
        const vf = document.getElementById('slotValidFrom')?.value || '';
        const vt = document.getElementById('slotValidTo')?.value || '';
        const label = document.getElementById('schSemesterPeriodLabel');
        if (!label) return;

        if (vf === state.semesterStart && vt === state.semesterEnd) {
            label.textContent = (vf && vt) ? ('весь семестр (' + vf + ' — ' + vt + ')') : 'без обмеження дат';
        } else if (vf || vt) {
            label.textContent = (vf || 'початок') + ' — ' + (vt || 'кінець');
        } else {
            label.textContent = 'без обмеження дат';
        }
    }

    function evaluateConflicts() {
        const dropdown = document.getElementById('schCourseDropdown');
        if (dropdown && dropdown.classList.contains('show')) {
            const searchInput = document.getElementById('schCourseSearchInput');
            renderCourseDropdownList(searchInput ? searchInput.value : '');
        }

        const box = document.getElementById('schConflictAlertBox');
        if (!box) return;

        const enrollmentId = document.getElementById('slotEnrollmentId')?.value;
        const en = state.enrollments.find(item => String(item.id) === String(enrollmentId));
        if (!en) {
            box.classList.add('d-none');
            return;
        }

        const editId = document.getElementById('slotId')?.value;
        const day = document.getElementById('slotDayOfWeek')?.value || 'MONDAY';
        const startStr = document.getElementById('slotStartTime')?.value || '';
        const endStr = document.getElementById('slotEndTime')?.value || '';
        const parity = document.getElementById('slotWeekParity')?.value || 'EVERY';
        const room = (document.getElementById('slotRoom')?.value || '').trim().toLowerCase();
        const validFrom = document.getElementById('slotValidFrom')?.value || '0000-01-01';
        const validTo = document.getElementById('slotValidTo')?.value || '9999-12-31';

        const startMin = timeToMinutes(startStr);
        const endMin = timeToMinutes(endStr);
        if (startMin === null || endMin === null) {
            box.classList.add('d-none');
            return;
        }
        if (endMin <= startMin) {
            box.className = 'alert alert-danger py-2 px-3 small rounded-3 mb-3';
            box.innerHTML = '<i class="fas fa-exclamation-circle me-2"></i>Час завершення уроку має бути пізніше за час початку.';
            return;
        }

        const conflicts = [];
        state.slots.forEach(other => {
            if (editId && String(other.id) === String(editId)) return;
            if (other.dayOfWeek !== day) return;

            const oStart = timeToMinutes(other.startTime);
            const oEnd = timeToMinutes(other.endTime);
            if (oStart === null || oEnd === null) return;
            if (!(startMin < oEnd && endMin > oStart)) return;

            const parityOverlap = parity === 'EVERY' || other.parity === 'EVERY' || parity === other.parity;
            if (!parityOverlap) return;

            const oFrom = other.validFrom || '0000-01-01';
            const oTo = other.validTo || '9999-12-31';
            if (!(validFrom <= oTo && oFrom <= validTo)) return;

            if (en.teacherId && other.teacherId && String(en.teacherId) === String(other.teacherId)) {
                conflicts.push('Викладач <strong>' + escapeHtml(en.teacherName) + '</strong> у цей час веде «'
                    + escapeHtml(other.subjectName) + '» (' + escapeHtml(other.targetName) + ').');
            }
            if (room && other.room && room === other.room.trim().toLowerCase()) {
                conflicts.push('Кабінет <strong>' + escapeHtml(other.room) + '</strong> уже зайнятий («'
                    + escapeHtml(other.subjectName) + '», ' + escapeHtml(other.targetName) + ').');
            }
            if (en.targetName === other.targetName) {
                conflicts.push('Для <strong>' + escapeHtml(en.targetName) + '</strong> у цей час уже стоїть «'
                    + escapeHtml(other.subjectName) + '».');
            }
        });

        if (conflicts.length > 0) {
            box.className = 'alert alert-warning py-2 px-3 small rounded-3 mb-3';
            box.innerHTML = '<div class="fw-bold mb-1"><i class="fas fa-exclamation-triangle me-1"></i>Виявлено накладку в розкладі:</div>'
                + conflicts.map(c => '<div>&bull; ' + c + '</div>').join('');
        } else {
            box.className = 'alert alert-success py-2 px-3 small rounded-3 mb-3';
            box.innerHTML = '<i class="fas fa-check-circle me-1"></i>Час вільний для обраного класу, викладача та кабінету.';
        }
    }

    function getModalInstance() {
        const el = document.getElementById('scheduleSlotModal');
        if (!el || typeof bootstrap === 'undefined') return null;
        return bootstrap.Modal.getOrCreateInstance(el);
    }

    function bindFormValidation() {
        const form = document.getElementById('scheduleSlotForm');
        if (!form || form.dataset.validationBound === 'true') return;
        form.dataset.validationBound = 'true';

        form.addEventListener('submit', function (e) {
            const enrollmentId = document.getElementById('slotEnrollmentId')?.value;
            if (!enrollmentId) {
                e.preventDefault();
                window.ScheduleWorkspace.enterCourseSearchMode(false);
                const searchInput = document.getElementById('schCourseSearchInput');
                if (searchInput) {
                    searchInput.classList.add('is-invalid');
                    searchInput.focus();
                }
            }
        });
    }

    function resetModalForm() {
        document.getElementById('slotId').value = '';
        document.getElementById('slotEnrollmentId').value = '';
        state.previousEnrollmentId = '';
        state.courseHighlightIndex = -1;
        state.courseListFilter = hasActiveCourseContext() ? 'CONTEXT' : 'ALL';

        updateSelectedCourseCard(null);
        document.getElementById('schCourseDropdown')?.classList.remove('show');

        const searchInput = document.getElementById('schCourseSearchInput');
        if (searchInput) {
            searchInput.value = '';
            searchInput.classList.remove('is-invalid');
        }
        document.getElementById('schCourseClearBtn')?.classList.add('d-none');
        document.getElementById('schCourseCancelEditBtn')?.classList.add('d-none');

        document.getElementById('slotRoom').value = '';
        document.getElementById('schModalToast').classList.add('d-none');
        document.getElementById('schConflictAlertBox').classList.add('d-none');

        document.getElementById('slotValidFrom').value = state.semesterStart;
        document.getElementById('slotValidTo').value = state.semesterEnd;
        document.getElementById('schCustomDatesWrap').classList.add('d-none');
        document.getElementById('schCustomDatesBtnLabel').textContent = 'Задати власні дати';
        updateSemesterLabel();

        if (state.perspective === 'room' && state.selectedEntity !== 'ALL') {
            document.getElementById('slotRoom').value = state.selectedEntity;
        }

        if (state.bells.length > 0) {
            window.ScheduleWorkspace.selectModalBell(state.bells[0].lessonNumber, state.bells[0].startTime, state.bells[0].endTime);
            document.getElementById('schManualTimeFields').classList.add('d-none');
            document.getElementById('schManualTimeToggleLabel').textContent = 'Змінити час вручну';
        } else {
            document.getElementById('slotLessonNumber').value = '1';
            document.getElementById('slotStartTime').value = '08:30';
            document.getElementById('slotEndTime').value = '09:15';
            syncBellPillHighlight();
        }

        window.ScheduleWorkspace.selectModalDay('MONDAY');
        window.ScheduleWorkspace.selectModalParity('EVERY');
    }

    function autoSelectSmartContextCourse() {
        if (!hasActiveCourseContext()) {
            window.ScheduleWorkspace.enterCourseSearchMode(false);
            return;
        }

        const contextCourses = state.enrollments
            .filter(isEnrollmentMatchingCurrentFilter)
            .sort((a, b) => a.slotCount - b.slotCount);

        const freeCourse = contextCourses.find(en => !getCourseAvailability(en).isBusy);
        if (freeCourse) {
            window.ScheduleWorkspace.selectCourse(freeCourse.id, true);
        } else {
            window.ScheduleWorkspace.enterCourseSearchMode(false);
        }
    }

    window.ScheduleWorkspace = {
        init: function () {
            if (!readStores()) return;
            renderUrlBanner();
            populateEntitySelect(false);
            renderModalBellPills();
            bindFormValidation();
            render();
        },

        setPerspective: function (perspective) {
            state.perspective = perspective;
            document.querySelectorAll('#schPerspectiveGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-perspective') === perspective);
            });
            populateEntitySelect(false);
            render();
        },

        onEntityChange: function (value) {
            state.selectedEntity = value;
            render();
        },

        setParityFilter: function (parity) {
            state.parityFilter = parity;
            document.querySelectorAll('#schParityFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-parity') === parity);
            });
            render();
        },

        onSearchInput: function (val) {
            state.searchQuery = val || '';
            render();
        },

        setViewMode: function (mode) {
            state.viewMode = mode;
            document.querySelectorAll('#schViewModeGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-view') === mode);
            });
            render();
        },

        openCreateModal: function () {
            resetModalForm();
            document.getElementById('schModalTitle').textContent = 'Новий слот розкладу';
            document.getElementById('schModalSubtitle').textContent = 'Оберіть курс, день тижня та номер уроку за дзвінками';
            document.getElementById('schSaveAndAddBtn')?.classList.remove('d-none');

            autoSelectSmartContextCourse();
            evaluateConflicts();
            getModalInstance()?.show();
        },

        openCellCreateModal: function (dayCode, lessonNumber, startTime, endTime, parity) {
            resetModalForm();
            document.getElementById('schModalTitle').textContent = 'Новий слот розкладу';
            document.getElementById('schModalSubtitle').textContent = 'Параметри клітинки підставлено автоматично';
            document.getElementById('schSaveAndAddBtn')?.classList.remove('d-none');

            this.selectModalDay(dayCode || 'MONDAY');
            this.selectModalParity(parity || 'EVERY');

            if (lessonNumber && startTime && endTime) {
                this.selectModalBell(lessonNumber, startTime, endTime);
            } else if (lessonNumber) {
                const bell = state.bells.find(b => b.lessonNumber === lessonNumber);
                if (bell) {
                    this.selectModalBell(bell.lessonNumber, bell.startTime, bell.endTime);
                } else {
                    document.getElementById('slotLessonNumber').value = lessonNumber;
                    syncBellPillHighlight();
                }
            }

            autoSelectSmartContextCourse();
            evaluateConflicts();
            getModalInstance()?.show();
        },

        openEditModal: function (slotId) {
            const slot = state.slots.find(s => s.id === slotId);
            if (!slot) return;

            resetModalForm();
            document.getElementById('schModalTitle').textContent = 'Редагування слоту розкладу';
            document.getElementById('schModalSubtitle').textContent = 'Змініть курс, час, кабінет або періодичність заняття';
            document.getElementById('schSaveAndAddBtn')?.classList.add('d-none');

            document.getElementById('slotId').value = slot.id;
            this.selectCourse(slot.enrollmentId, true);
            this.selectModalDay(slot.dayOfWeek);
            this.selectModalParity(slot.parity);

            document.getElementById('slotLessonNumber').value = slot.lessonNumber || '';
            document.getElementById('slotStartTime').value = slot.startTime || '08:30';
            document.getElementById('slotEndTime').value = slot.endTime || '09:15';
            document.getElementById('slotRoom').value = slot.room || '';
            document.getElementById('slotValidFrom').value = slot.validFrom || '';
            document.getElementById('slotValidTo').value = slot.validTo || '';

            syncBellPillHighlight();
            updateSemesterLabel();

            if (hasCustomDates(slot)) {
                document.getElementById('schCustomDatesWrap').classList.remove('d-none');
                document.getElementById('schCustomDatesBtnLabel').textContent = 'Сховати дати';
            }

            evaluateConflicts();
            getModalInstance()?.show();
        },

        duplicateSlot: function (slotId) {
            const slot = state.slots.find(s => s.id === slotId);
            if (!slot) return;

            resetModalForm();
            document.getElementById('schModalTitle').textContent = 'Копіювання слоту розкладу';
            document.getElementById('schModalSubtitle').textContent = 'Оберіть інший день тижня або урок для копії';
            document.getElementById('schSaveAndAddBtn')?.classList.remove('d-none');

            document.getElementById('slotId').value = '';
            this.selectCourse(slot.enrollmentId, true);
            this.selectModalDay(slot.dayOfWeek);
            this.selectModalParity(slot.parity);

            document.getElementById('slotLessonNumber').value = slot.lessonNumber || '';
            document.getElementById('slotStartTime').value = slot.startTime || '08:30';
            document.getElementById('slotEndTime').value = slot.endTime || '09:15';
            document.getElementById('slotRoom').value = slot.room || '';
            document.getElementById('slotValidFrom').value = slot.validFrom || '';
            document.getElementById('slotValidTo').value = slot.validTo || '';

            syncBellPillHighlight();
            updateSemesterLabel();
            evaluateConflicts();
            getModalInstance()?.show();
        },

        deleteSlot: function (slotId) {
            if (!confirm('Видалити цей слот із розкладу?')) return;
            const input = document.getElementById('schDeleteSlotId');
            const form = document.getElementById('schDeleteForm');
            if (input && form) {
                input.value = slotId;
                form.submit();
            }
        },

        enterCourseSearchMode: function (shouldFocus) {
            const currentId = document.getElementById('slotEnrollmentId')?.value || '';
            if (currentId) {
                state.previousEnrollmentId = currentId;
            }

            updateSelectedCourseCard(null);
            const cancelBtn = document.getElementById('schCourseCancelEditBtn');
            if (cancelBtn) {
                cancelBtn.classList.toggle('d-none', !state.previousEnrollmentId);
            }

            const searchInput = document.getElementById('schCourseSearchInput');
            if (searchInput) {
                searchInput.value = '';
                searchInput.classList.remove('is-invalid');
            }
            state.courseHighlightIndex = 0;
            this.openCourseDropdown();

            if (shouldFocus !== false && searchInput) {
                setTimeout(() => searchInput.focus(), 10);
            }
        },

        cancelCourseSearchMode: function () {
            document.getElementById('schCourseDropdown')?.classList.remove('show');
            if (state.previousEnrollmentId) {
                this.selectCourse(state.previousEnrollmentId, true);
            }
        },

        clearCourseSearch: function () {
            const searchInput = document.getElementById('schCourseSearchInput');
            if (searchInput) {
                searchInput.value = '';
                searchInput.focus();
            }
            state.courseHighlightIndex = 0;
            renderCourseDropdownList('');
        },

        setCourseListFilter: function (filter) {
            state.courseListFilter = filter;
            state.courseHighlightIndex = 0;
            const searchInput = document.getElementById('schCourseSearchInput');
            renderCourseDropdownList(searchInput ? searchInput.value : '');
        },

        openCourseDropdown: function () {
            const input = document.getElementById('schCourseSearchInput');
            renderCourseDropdownList(input ? input.value : '');
            document.getElementById('schCourseDropdown')?.classList.add('show');
        },

        filterCourseDropdown: function (text) {
            document.getElementById('slotEnrollmentId').value = '';
            state.courseHighlightIndex = 0;
            renderCourseDropdownList(text);
            document.getElementById('schCourseDropdown')?.classList.add('show');
        },

        onCourseSearchKeydown: function (e) {
            const dd = document.getElementById('schCourseDropdown');
            const items = Array.from(document.querySelectorAll('#schCourseOptionsList .sch-course-option'));

            if (e.key === 'ArrowDown') {
                e.preventDefault();
                if (!dd.classList.contains('show')) {
                    this.openCourseDropdown();
                    return;
                }
                if (items.length > 0) {
                    state.courseHighlightIndex = (state.courseHighlightIndex + 1) % items.length;
                    items.forEach((el, i) => el.classList.toggle('highlighted', i === state.courseHighlightIndex));
                    items[state.courseHighlightIndex]?.scrollIntoView({ block: 'nearest' });
                }
            } else if (e.key === 'ArrowUp') {
                e.preventDefault();
                if (items.length > 0) {
                    state.courseHighlightIndex = (state.courseHighlightIndex - 1 + items.length) % items.length;
                    items.forEach((el, i) => el.classList.toggle('highlighted', i === state.courseHighlightIndex));
                    items[state.courseHighlightIndex]?.scrollIntoView({ block: 'nearest' });
                }
            } else if (e.key === 'Enter') {
                if (dd && dd.classList.contains('show') && items.length > 0) {
                    e.preventDefault();
                    const targetItem = items[state.courseHighlightIndex >= 0 ? state.courseHighlightIndex : 0];
                    const enId = targetItem?.getAttribute('data-en-id');
                    if (enId) {
                        this.selectCourse(enId, false, true);
                    }
                }
            } else if (e.key === 'Escape') {
                if (dd && dd.classList.contains('show')) {
                    e.preventDefault();
                    e.stopPropagation();
                    dd.classList.remove('show');
                    if (state.previousEnrollmentId && !document.getElementById('slotEnrollmentId')?.value) {
                        this.selectCourse(state.previousEnrollmentId, true);
                    }
                }
            }
        },

        selectCourse: function (enrollmentId, silent, focusRoomAfter) {
            const en = state.enrollments.find(item => String(item.id) === String(enrollmentId));
            if (!en) return;

            document.getElementById('slotEnrollmentId').value = en.id;
            state.previousEnrollmentId = en.id;

            const searchInput = document.getElementById('schCourseSearchInput');
            if (searchInput) {
                searchInput.value = '';
                searchInput.classList.remove('is-invalid');
            }

            updateSelectedCourseCard(en);
            document.getElementById('schCourseDropdown')?.classList.remove('show');

            if (!silent) {
                evaluateConflicts();
            }
            if (focusRoomAfter) {
                const roomInput = document.getElementById('slotRoom');
                if (roomInput && !roomInput.value) {
                    setTimeout(() => roomInput.focus(), 10);
                }
            }
        },

        selectModalDay: function (dayCode) {
            document.getElementById('slotDayOfWeek').value = dayCode;
            document.querySelectorAll('#schModalDayPills .sch-day-pill').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-day') === dayCode);
            });
            evaluateConflicts();
        },

        selectModalBell: function (lessonNum, startTime, endTime) {
            document.getElementById('slotLessonNumber').value = lessonNum;
            document.getElementById('slotStartTime').value = formatTime(startTime);
            document.getElementById('slotEndTime').value = formatTime(endTime);
            syncBellPillHighlight();
            evaluateConflicts();
        },

        toggleManualTime: function () {
            const wrap = document.getElementById('schManualTimeFields');
            const lbl = document.getElementById('schManualTimeToggleLabel');
            if (!wrap) return;
            const isHidden = wrap.classList.contains('d-none');
            wrap.classList.toggle('d-none', !isHidden);
            if (lbl) lbl.textContent = isHidden ? 'Сховати ручний час' : 'Змінити час вручну';
        },

        onManualTimeInput: function () {
            syncBellPillHighlight();
            evaluateConflicts();
        },

        selectModalParity: function (parity) {
            document.getElementById('slotWeekParity').value = parity;
            document.querySelectorAll('#schModalParityPills .sch-parity-pill').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-parity') === parity);
            });
            evaluateConflicts();
        },

        toggleCustomDates: function () {
            const wrap = document.getElementById('schCustomDatesWrap');
            const lbl = document.getElementById('schCustomDatesBtnLabel');
            if (!wrap) return;
            const isHidden = wrap.classList.contains('d-none');
            wrap.classList.toggle('d-none', !isHidden);
            if (lbl) lbl.textContent = isHidden ? 'Сховати дати' : 'Задати власні дати';
        },

        resetDatesToSemester: function () {
            document.getElementById('slotValidFrom').value = state.semesterStart;
            document.getElementById('slotValidTo').value = state.semesterEnd;
            updateSemesterLabel();
            evaluateConflicts();
        },

        evaluateConflicts: evaluateConflicts,

        submitAndContinue: async function () {
            const form = document.getElementById('scheduleSlotForm');
            const enrollmentId = document.getElementById('slotEnrollmentId')?.value;
            if (!enrollmentId) {
                this.enterCourseSearchMode(false);
                const searchInput = document.getElementById('schCourseSearchInput');
                if (searchInput) {
                    searchInput.classList.add('is-invalid');
                    searchInput.focus();
                }
                return;
            }

            const toast = document.getElementById('schModalToast');
            const btn = document.getElementById('schSaveAndAddBtn');
            if (btn) btn.disabled = true;

            try {
                const formData = new URLSearchParams(new FormData(form));
                const response = await fetch(form.getAttribute('action'), {
                    method: 'POST',
                    body: formData,
                    headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
                });

                const finalUrl = response.url || '';
                if (finalUrl.includes('error=')) {
                    const errCode = new URL(finalUrl).searchParams.get('error');
                    const box = document.getElementById('schConflictAlertBox');
                    if (box) {
                        box.className = 'alert alert-danger py-2 px-3 small rounded-3 mb-3';
                        box.innerHTML = '<i class="fas fa-exclamation-triangle me-1"></i>Не вдалося зберегти: виявлено конфлікт (' + escapeHtml(errCode) + ').';
                    }
                } else {
                    const en = state.enrollments.find(item => String(item.id) === String(enrollmentId));
                    if (en) {
                        state.slots.push({
                            id: Date.now(),
                            enrollmentId: en.id,
                            targetName: en.targetName,
                            isGroup: en.isGroup,
                            groupId: en.groupId,
                            studentId: en.studentId,
                            subjectName: en.subjectName,
                            teacherId: en.teacherId,
                            teacherName: en.teacherName,
                            dayOfWeek: document.getElementById('slotDayOfWeek').value,
                            startTime: document.getElementById('slotStartTime').value,
                            endTime: document.getElementById('slotEndTime').value,
                            lessonNumber: document.getElementById('slotLessonNumber').value ? parseInt(document.getElementById('slotLessonNumber').value, 10) : null,
                            room: document.getElementById('slotRoom').value,
                            parity: document.getElementById('slotWeekParity').value,
                            validFrom: document.getElementById('slotValidFrom').value,
                            validTo: document.getElementById('slotValidTo').value
                        });
                        en.slotCount = (en.slotCount || 0) + 1;
                        updateSelectedCourseCard(en);
                        state.hasQuickAdded = true;
                        render();
                    }

                    if (toast) {
                        toast.classList.remove('d-none');
                        toast.innerHTML = '<i class="fas fa-check-circle me-1"></i>Слот збережено! Оберіть наступний день або урок.';
                    }
                    evaluateConflicts();
                }
            } catch (e) {
                form.submit();
            } finally {
                if (btn) btn.disabled = false;
            }
        }
    };

    document.addEventListener('click', function (e) {
        const picker = document.getElementById('schCoursePicker');
        const dd = document.getElementById('schCourseDropdown');
        if (picker && dd && !picker.contains(e.target)) {
            dd.classList.remove('show');
            if (state.previousEnrollmentId && !document.getElementById('slotEnrollmentId')?.value) {
                window.ScheduleWorkspace.selectCourse(state.previousEnrollmentId, true);
            }
        }
    });

    document.addEventListener('shown.bs.modal', function (e) {
        if (e.target && e.target.id === 'scheduleSlotModal') {
            const searchWrap = document.getElementById('schCourseSearchWrap');
            const searchInput = document.getElementById('schCourseSearchInput');
            if (searchWrap && !searchWrap.classList.contains('d-none') && searchInput) {
                searchInput.focus();
            }
        }
    });

    document.addEventListener('hidden.bs.modal', function (e) {
        if (e.target && e.target.id === 'scheduleSlotModal' && state.hasQuickAdded) {
            state.hasQuickAdded = false;
            window.location.href = '/admin/dashboard?activeTab=schedule&saved=schedule';
        }
    });

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => window.ScheduleWorkspace.init());
    } else {
        window.ScheduleWorkspace.init();
    }

    document.addEventListener('htmx:afterSettle', () => {
        if (document.getElementById('scheduleWorkspaceRoot')) {
            window.ScheduleWorkspace.init();
        }
    });
})();