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

    const shiftIdEl = document.getElementById('bellShiftId');
    if (shiftIdEl) {
        shiftIdEl.value = btn.getAttribute('data-shift-id') || '';
    }
    const shiftNameEl = document.getElementById('bellShiftName');
    if (shiftNameEl) {
        shiftNameEl.value = btn.getAttribute('data-shift') || '';
    }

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
        shifts: [],
        perspective: 'target', // 'target' | 'teacher' | 'room'
        selectedEntity: 'ALL',
        parityFilter: 'ALL',   // 'ALL' | 'NUMERATOR' | 'DENOMINATOR'
        shiftFilter: 'ALL',    // 'ALL' | '<shiftId>'
        searchQuery: '',
        viewMode: 'matrix',    // 'matrix' | 'list'
        semesterStart: '',
        semesterEnd: '',
        hasQuickAdded: false,
        courseListFilter: 'ALL', // 'CONTEXT' | 'ALL' | 'UNSCHEDULED' | 'GROUP' | 'INDIVIDUAL'
        courseHighlightIndex: -1,
        previousEnrollmentId: '',
        modalShiftId: ''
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
            shiftId: el.getAttribute('data-shift-id') || '',
            shiftName: el.getAttribute('data-shift-name') || '',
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
            shiftId: el.getAttribute('data-shift-id') || '',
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
            shiftId: el.getAttribute('data-shift-id') || '',
            shiftName: el.getAttribute('data-shift-name') || '',
            slotCount: parseInt(el.getAttribute('data-slot-count') || '0', 10)
        }));

        state.shifts = Array.from(document.querySelectorAll('#scheduleShiftsStore .js-shift-item')).map(el => ({
            id: el.getAttribute('data-id') || '',
            name: el.getAttribute('data-name') || ''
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

    function getEffectiveShiftFilter() {
        if (state.shiftFilter !== 'ALL') {
            return String(state.shiftFilter);
        }
        if (state.perspective === 'target' && state.selectedEntity !== 'ALL') {
            const matchingEnrollments = state.enrollments.filter(isEnrollmentMatchingCurrentFilter);
            const shiftIds = new Set(matchingEnrollments.map(e => e.shiftId).filter(Boolean));
            if (shiftIds.size === 1) {
                return Array.from(shiftIds)[0];
            }
        }
        return '';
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

            if (state.shiftFilter !== 'ALL') {
                if (String(slot.shiftId || '') !== String(state.shiftFilter)) {
                    return false;
                }
            }

            if (q) {
                const hay = (slot.targetName + ' ' + slot.subjectName + ' ' + slot.teacherName + ' ' + slot.room + ' ' + slot.shiftName).toLowerCase();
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
              + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + opts.dayCode + '\', ' + (opts.lessonNumber || 'null') + ', \'' + (opts.startTime || '') + '\', \'' + (opts.endTime || '') + '\', \'EVERY\', \'' + escapeHtml(opts.shiftId || '') + '\')">'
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
        const effectiveShiftId = getEffectiveShiftFilter();

        const visibleDays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'];
        if (filtered.some(s => s.dayOfWeek === 'SATURDAY')) {
            visibleDays.push('SATURDAY');
        }
        if (filtered.some(s => s.dayOfWeek === 'SUNDAY')) {
            visibleDays.push('SUNDAY');
        }

        const visibleBells = effectiveShiftId
            ? state.bells.filter(b => String(b.shiftId) === String(effectiveShiftId))
            : state.bells;

        const rowMap = new Map();
        if (visibleBells.length > 0) {
            visibleBells.forEach(b => {
                const rowKey = (b.shiftId || '0') + ':' + b.lessonNumber;
                rowMap.set(rowKey, {
                    key: rowKey,
                    shiftId: b.shiftId || '',
                    shiftName: b.shiftName || '',
                    lessonNumber: b.lessonNumber,
                    startTime: b.startTime,
                    endTime: b.endTime,
                    label: b.lessonNumber + ' урок'
                });
            });
        } else {
            for (let i = 1; i <= 7; i++) {
                rowMap.set('0:' + i, {
                    key: '0:' + i,
                    shiftId: effectiveShiftId || '',
                    shiftName: '',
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
                const slotShiftKey = s.shiftId || effectiveShiftId || '0';
                const rowKey = slotShiftKey + ':' + s.lessonNumber;
                if (!rowMap.has(rowKey)) {
                    rowMap.set(rowKey, {
                        key: rowKey,
                        shiftId: s.shiftId || '',
                        shiftName: s.shiftName || '',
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

        const shiftOrderMap = new Map(state.shifts.map((sh, idx) => [String(sh.id), idx]));
        const rows = Array.from(rowMap.values()).sort((a, b) => {
            const sa = shiftOrderMap.has(String(a.shiftId)) ? shiftOrderMap.get(String(a.shiftId)) : 999;
            const sb = shiftOrderMap.has(String(b.shiftId)) ? shiftOrderMap.get(String(b.shiftId)) : 999;
            if (sa !== sb) return sa - sb;
            if (a.lessonNumber !== b.lessonNumber) return a.lessonNumber - b.lessonNumber;
            return (a.startTime || '').localeCompare(b.startTime || '');
        });

        if (hasUnnumberedSlots) {
            rows.push({
                key: 'unnumbered',
                shiftId: effectiveShiftId || '',
                shiftName: '',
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
            const showShiftBadge = state.shifts.length > 1 && !effectiveShiftId && row.shiftName;
            html += '<tr>';
            html += '<td class="sch-bell-cell">'
                + '<div class="sch-bell-num">' + escapeHtml(row.label) + '</div>'
                + (showShiftBadge
                    ? '<div class="mb-1"><span class="badge bg-secondary bg-opacity-10 text-secondary border" style="font-size: 0.65rem;">'
                      + escapeHtml(row.shiftName) + '</span></div>'
                    : '')
                + (row.startTime && row.endTime
                    ? '<div class="sch-bell-time">' + escapeHtml(row.startTime + ' – ' + row.endTime) + '</div>'
                    : '<div class="sch-bell-time">Індивід. час</div>')
                + '</td>';

            visibleDays.forEach(dayCode => {
                const info = DAY_LABELS[dayCode];
                const isToday = info.jsDay === todayJsDay;
                const cellSlots = filtered.filter(s => {
                    if (s.dayOfWeek !== dayCode) return false;
                    if (row.lessonNumber === null) return s.lessonNumber == null;
                    if (s.lessonNumber !== row.lessonNumber) return false;
                    if (row.shiftId && s.shiftId) {
                        return String(s.shiftId) === String(row.shiftId);
                    }
                    return true;
                }).sort((a, b) => a.startTime.localeCompare(b.startTime));

                html += '<td class="' + (isToday ? 'sch-today-cell' : '') + '"><div class="sch-cell-inner">';

                if (cellSlots.length === 0) {
                    html += '<button type="button" class="sch-empty-cell-btn" '
                        + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'EVERY\', \'' + escapeHtml(row.shiftId || '') + '\')">'
                        + '<i class="fas fa-plus fa-sm"></i><span>Додати</span></button>';
                } else if (cellSlots.length === 1 && cellSlots[0].parity === 'EVERY') {
                    html += buildSlotCardHtml(cellSlots[0], {
                        fullCell: true,
                        dayCode: dayCode,
                        lessonNumber: row.lessonNumber,
                        startTime: row.startTime,
                        endTime: row.endTime,
                        shiftId: row.shiftId || ''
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
                                + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'NUMERATOR\', \'' + escapeHtml(row.shiftId || '') + '\')">'
                                + '+ Додати на Чисельник</button>';
                        }

                        html += '<div class="sch-parity-divider"></div>';

                        if (denSlots.length > 0) {
                            denSlots.forEach(s => { html += buildSlotCardHtml(s, { halfCell: denSlots.length === 1 }); });
                        } else {
                            html += '<button type="button" class="sch-half-add-btn" '
                                + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'DENOMINATOR\', \'' + escapeHtml(row.shiftId || '') + '\')">'
                                + '+ Додати на Знаменник</button>';
                        }
                    } else {
                        cellSlots.forEach(s => {
                            html += buildSlotCardHtml(s);
                        });
                        html += '<button type="button" class="sch-cell-quick-add" '
                            + 'onclick="ScheduleWorkspace.openCellCreateModal(\'' + dayCode + '\', ' + (row.lessonNumber || 'null') + ', \'' + (row.startTime || '') + '\', \'' + (row.endTime || '') + '\', \'EVERY\', \'' + escapeHtml(row.shiftId || '') + '\')">'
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

        const activeShift = state.modalShiftId || (state.shifts[0]?.id || '');
        const bellsToShow = activeShift
            ? state.bells.filter(b => !b.shiftId || String(b.shiftId) === String(activeShift))
            : state.bells;

        container.innerHTML = bellsToShow.map(b =>
            '<button type="button" class="sch-bell-pill" data-lesson="' + b.lessonNumber + '" '
            + 'data-shift-id="' + escapeHtml(b.shiftId || '') + '" '
            + 'data-start="' + escapeHtml(b.startTime) + '" data-end="' + escapeHtml(b.endTime) + '" '
            + 'onclick="ScheduleWorkspace.selectModalBell(' + b.lessonNumber + ', \'' + escapeHtml(b.startTime) + '\', \'' + escapeHtml(b.endTime) + '\', \'' + escapeHtml(b.shiftId || '') + '\')">'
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
            const btnShift = btn.getAttribute('data-shift-id') || '';
            const shiftMatch = !btnShift || !state.modalShiftId || btnShift === String(state.modalShiftId);
            const match = shiftMatch
                && btn.getAttribute('data-lesson') === String(currentNum)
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
                +        (en.shiftName ? ' &middot; <span class="text-muted">' + escapeHtml(en.shiftName) + '</span>' : '')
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
            const typeText = en.isGroup ? 'Груповий курс' : 'Індивідуальний';
            badge.textContent = en.shiftName ? (typeText + ' · ' + en.shiftName) : typeText;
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

        const defaultShiftId = getEffectiveShiftFilter() || (state.shifts[0]?.id || '');
        window.ScheduleWorkspace.selectModalShift(defaultShiftId, true);

        const shiftBells = defaultShiftId
            ? state.bells.filter(b => !b.shiftId || String(b.shiftId) === String(defaultShiftId))
            : state.bells;

        if (shiftBells.length > 0) {
            window.ScheduleWorkspace.selectModalBell(shiftBells[0].lessonNumber, shiftBells[0].startTime, shiftBells[0].endTime, shiftBells[0].shiftId);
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

        setShiftFilter: function (shiftId) {
            state.shiftFilter = String(shiftId || 'ALL');
            document.querySelectorAll('#schShiftFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-shift') === state.shiftFilter);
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

        openCellCreateModal: function (dayCode, lessonNumber, startTime, endTime, parity, shiftId) {
            resetModalForm();
            document.getElementById('schModalTitle').textContent = 'Новий слот розкладу';
            document.getElementById('schModalSubtitle').textContent = 'Параметри клітинки підставлено автоматично';
            document.getElementById('schSaveAndAddBtn')?.classList.remove('d-none');

            if (shiftId) {
                this.selectModalShift(shiftId, true);
            }

            this.selectModalDay(dayCode || 'MONDAY');
            this.selectModalParity(parity || 'EVERY');

            if (lessonNumber && startTime && endTime) {
                this.selectModalBell(lessonNumber, startTime, endTime, shiftId || state.modalShiftId);
            } else if (lessonNumber) {
                const activeShift = shiftId || state.modalShiftId;
                const bell = state.bells.find(b =>
                    b.lessonNumber === lessonNumber && (!activeShift || !b.shiftId || String(b.shiftId) === String(activeShift))
                );
                if (bell) {
                    this.selectModalBell(bell.lessonNumber, bell.startTime, bell.endTime, bell.shiftId);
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
            this.selectModalShift(slot.shiftId || state.modalShiftId, true);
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
            this.selectModalShift(slot.shiftId || state.modalShiftId, true);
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

            if (en.shiftId) {
                const isEditing = Boolean(document.getElementById('slotId')?.value);
                this.selectModalShift(en.shiftId, isEditing);
            }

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

        selectModalShift: function (shiftId, keepCurrentTime) {
            state.modalShiftId = String(shiftId || '');
            const hiddenShift = document.getElementById('slotShiftId');
            if (hiddenShift) hiddenShift.value = state.modalShiftId;

            document.querySelectorAll('#schModalShiftPills .sch-parity-pill').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-shift-id') === state.modalShiftId);
            });

            renderModalBellPills();

            if (!keepCurrentTime && state.modalShiftId) {
                const currentNum = parseInt(document.getElementById('slotLessonNumber')?.value || '1', 10);
                const matchingBell = state.bells.find(b =>
                    String(b.shiftId) === state.modalShiftId && b.lessonNumber === currentNum
                ) || state.bells.find(b => String(b.shiftId) === state.modalShiftId);

                if (matchingBell) {
                    this.selectModalBell(matchingBell.lessonNumber, matchingBell.startTime, matchingBell.endTime, matchingBell.shiftId);
                }
            } else {
                syncBellPillHighlight();
            }
        },

        selectModalDay: function (dayCode) {
            document.getElementById('slotDayOfWeek').value = dayCode;
            document.querySelectorAll('#schModalDayPills .sch-day-pill').forEach(btn => {
                btn.classList.toggle('active', btn.getAttribute('data-day') === dayCode);
            });
            evaluateConflicts();
        },

        selectModalBell: function (lessonNum, startTime, endTime, shiftId) {
            document.getElementById('slotLessonNumber').value = lessonNum;
            document.getElementById('slotStartTime').value = formatTime(startTime);
            document.getElementById('slotEndTime').value = formatTime(endTime);
            if (shiftId && String(shiftId) !== state.modalShiftId) {
                state.modalShiftId = String(shiftId);
                const hiddenShift = document.getElementById('slotShiftId');
                if (hiddenShift) hiddenShift.value = state.modalShiftId;
                document.querySelectorAll('#schModalShiftPills .sch-parity-pill').forEach(btn => {
                    btn.classList.toggle('active', btn.getAttribute('data-shift-id') === state.modalShiftId);
                });
            }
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
                        const activeShiftObj = state.shifts.find(sh => String(sh.id) === String(state.modalShiftId));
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
                            shiftId: state.modalShiftId || en.shiftId || '',
                            shiftName: activeShiftObj ? activeShiftObj.name : (en.shiftName || ''),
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

/* ==================== КОНСТРУКТОР КЛАСІВ ТА ПІДГРУП ==================== */

const classConstructorState = {
    groupId: null,
    currentStep: 1,
    allSubjects: [],
    allTeachers: [],
    allStudents: [],
    selectedSubjects: [], // [{ subjectId, subjectName, journalOrder, teacherId, hasSubgroups }]
    selectedStudents: [], // [{ studentId, fullName, username, studyMode }]
    subgroupsBySubject: {} // { subjectId: [{ subgroupId, name, teacherId, studentIds }] }
};

const subgroupSplitState = {
    parentGroupId: null,
    parentGroupName: '',
    subjectId: null,
    subjectName: '',
    journalOrder: 100,
    onsiteStudents: [], // [{ studentId, fullName }]
    subgroups: []       // [{ subgroupId, name, teacherId, studentIds: [] }]
};

function loadConstructorDictionariesFromDom() {
    classConstructorState.allSubjects = Array.from(document.querySelectorAll('#ctorSubjectsSource > div')).map(el => ({
        id: Number(el.dataset.id),
        name: el.dataset.name || ''
    }));

    classConstructorState.allTeachers = Array.from(document.querySelectorAll('#ctorTeachersSource > div')).map(el => ({
        id: Number(el.dataset.id),
        name: el.dataset.name || '',
        spec: el.dataset.spec || ''
    }));

    classConstructorState.allStudents = Array.from(document.querySelectorAll('#ctorStudentsSource > div')).map(el => ({
        id: Number(el.dataset.id),
        name: el.dataset.name || '',
        username: el.dataset.username || ''
    }));
}

function escapeHtmlSafe(str) {
    if (str === null || str === undefined) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

function showConstructorAlert(msg) {
    const box = document.getElementById('ctorAlertBox');
    if (!box) return;
    if (!msg) {
        box.classList.add('d-none');
        box.textContent = '';
    } else {
        box.textContent = msg;
        box.classList.remove('d-none');
    }
}

function switchConstructorStep(step) {
    classConstructorState.currentStep = step;
    showConstructorAlert(null);

    document.querySelectorAll('#ctorStepTabs .nav-link').forEach(btn => {
        const s = Number(btn.dataset.step);
        btn.classList.toggle('active', s === step);
        const badge = btn.querySelector('.badge.rounded-circle');
        if (badge) {
            badge.className = s === step
                ? 'badge bg-white text-primary rounded-circle me-1'
                : 'badge bg-secondary text-white rounded-circle me-1';
        }
    });

    [1, 2, 3].forEach(s => {
        const panel = document.getElementById('ctorStepPanel' + s);
        if (panel) panel.classList.toggle('d-none', s !== step);
    });

    const prevBtn = document.getElementById('ctorPrevBtn');
    const nextBtn = document.getElementById('ctorNextBtn');
    if (prevBtn) prevBtn.classList.toggle('d-none', step === 1);
    if (nextBtn) nextBtn.classList.toggle('d-none', step === 3);

    if (step === 2) {
        renderConstructorAvailableSubjects();
        renderConstructorSelectedSubjects();
    } else if (step === 3) {
        renderConstructorAvailableStudents();
        renderConstructorSelectedStudents();
    }
}

function nextConstructorStep() {
    if (classConstructorState.currentStep === 1) {
        const name = (document.getElementById('ctorGroupName')?.value || '').trim();
        if (!name) {
            showConstructorAlert('Вкажіть назву класу або групи перед переходом далі.');
            document.getElementById('ctorGroupName')?.focus();
            return;
        }
    }
    if (classConstructorState.currentStep < 3) {
        switchConstructorStep(classConstructorState.currentStep + 1);
    }
}

function prevConstructorStep() {
    if (classConstructorState.currentStep > 1) {
        switchConstructorStep(classConstructorState.currentStep - 1);
    }
}

function updateConstructorCounters() {
    const subjBadge = document.getElementById('ctorSubjectsCountBadge');
    const studBadge = document.getElementById('ctorStudentsCountBadge');
    if (subjBadge) subjBadge.textContent = classConstructorState.selectedSubjects.length;
    if (studBadge) studBadge.textContent = classConstructorState.selectedStudents.length;

    const onsiteCount = classConstructorState.selectedStudents.filter(s => s.studyMode !== 'INDIVIDUAL').length;
    const indCount = classConstructorState.selectedStudents.filter(s => s.studyMode === 'INDIVIDUAL').length;
    const onsiteEl = document.getElementById('ctorOnsiteCount');
    const indEl = document.getElementById('ctorIndividualCount');
    if (onsiteEl) onsiteEl.textContent = onsiteCount;
    if (indEl) indEl.textContent = indCount;
}

async function openClassConstructorModal(groupId, initialStep = 1) {
    loadConstructorDictionariesFromDom();
    showConstructorAlert(null);

    classConstructorState.groupId = groupId || null;
    classConstructorState.selectedSubjects = [];
    classConstructorState.selectedStudents = [];
    classConstructorState.subgroupsBySubject = {};

    const titleEl = document.getElementById('ctorModalTitle');
    const subtitleEl = document.getElementById('ctorModalSubtitle');
    const nameInput = document.getElementById('ctorGroupName');
    const typeSelect = document.getElementById('ctorGroupType');
    const yearInput = document.getElementById('ctorAcademicYear');
    const curatorSelect = document.getElementById('ctorCuratorId');

    if (!groupId) {
        if (titleEl) titleEl.textContent = 'Створення нового класу / групи';
        if (subtitleEl) subtitleEl.textContent = 'Крок за кроком: основні дані, навчальний план із порядком у журналі та учні';
        if (nameInput) nameInput.value = '';
        if (typeSelect && typeSelect.options.length > 0) typeSelect.selectedIndex = 0;
        if (yearInput) yearInput.value = '2026-2027';
        if (curatorSelect) curatorSelect.value = '';

        updateConstructorCounters();
        switchConstructorStep(initialStep);
        bootstrap.Modal.getOrCreateInstance(document.getElementById('classConstructorModal')).show();
        return;
    }

    try {
        const resp = await fetch(`/admin/api/classes/${groupId}`);
        const data = await resp.json();
        if (!resp.ok) {
            alert(data.error || 'Не вдалося завантажити дані класу');
            return;
        }

        if (titleEl) titleEl.textContent = `Редагування: ${data.name}`;
        if (subtitleEl) subtitleEl.textContent = 'Змінюйте навчальний план, порядок дисциплін у табелі, підгрупи та форми навчання учнів';
        if (nameInput) nameInput.value = data.name || '';
        if (typeSelect && data.groupType) typeSelect.value = data.groupType;
        if (yearInput) yearInput.value = data.academicYear || '2026-2027';
        if (curatorSelect) curatorSelect.value = data.curatorId ? String(data.curatorId) : '';

        classConstructorState.selectedSubjects = (data.subjects || []).map(s => ({
            subjectId: s.subjectId,
            subjectName: s.subjectName,
            journalOrder: s.journalOrder || 100,
            teacherId: s.teacherId || null,
            hasSubgroups: Boolean(s.hasSubgroups)
        }));

        const studentMetaById = new Map(classConstructorState.allStudents.map(st => [st.id, st]));
        classConstructorState.selectedStudents = (data.students || []).map(st => {
            const meta = studentMetaById.get(st.studentId);
            return {
                studentId: st.studentId,
                fullName: st.fullName || (meta ? meta.name : `Учень #${st.studentId}`),
                username: meta ? meta.username : '',
                studyMode: st.studyMode || 'ONSITE'
            };
        });

        classConstructorState.subgroupsBySubject = data.subgroupsBySubject || {};

        updateConstructorCounters();
        switchConstructorStep(initialStep);
        bootstrap.Modal.getOrCreateInstance(document.getElementById('classConstructorModal')).show();
    } catch (e) {
        alert('Помилка з’єднання із сервером при завантаженні класу.');
    }
}

/* --- КРОК 2: Дисципліни та порядок у журналі --- */

function renderConstructorAvailableSubjects() {
    const container = document.getElementById('ctorAvailableSubjectsList');
    if (!container) return;

    const query = (document.getElementById('ctorSubjectSearch')?.value || '').trim().toLowerCase();
    const selectedIds = new Set(classConstructorState.selectedSubjects.map(s => s.subjectId));

    const filtered = classConstructorState.allSubjects.filter(s =>
        !query || s.name.toLowerCase().includes(query)
    );

    if (filtered.length === 0) {
        container.innerHTML = '<div class="text-muted small text-center py-3">Дисциплін не знайдено</div>';
        return;
    }

    container.innerHTML = filtered.map(subj => {
        const checked = selectedIds.has(subj.id);
        return `
            <label class="list-group-item list-group-item-action d-flex align-items-center gap-2 py-2 px-3 bg-white border-bottom" style="cursor: pointer;">
                <input type="checkbox" class="form-check-input mt-0"
                       ${checked ? 'checked' : ''}
                       onchange="toggleConstructorSubject(${subj.id}, this.checked)">
                <span class="small fw-medium text-dark">${escapeHtmlSafe(subj.name)}</span>
            </label>
        `;
    }).join('');
}

function toggleConstructorSubject(subjectId, isSelected) {
    if (isSelected) {
        if (classConstructorState.selectedSubjects.some(s => s.subjectId === subjectId)) return;
        const subjMeta = classConstructorState.allSubjects.find(s => s.id === subjectId);
        if (!subjMeta) return;

        const maxOrder = classConstructorState.selectedSubjects.reduce(
            (max, item) => Math.max(max, Number(item.journalOrder) || 0), 0
        );

        classConstructorState.selectedSubjects.push({
            subjectId: subjMeta.id,
            subjectName: subjMeta.name,
            journalOrder: maxOrder + 1,
            teacherId: null,
            hasSubgroups: Boolean(classConstructorState.subgroupsBySubject[subjMeta.id]?.length)
        });
    } else {
        classConstructorState.selectedSubjects = classConstructorState.selectedSubjects.filter(
            s => s.subjectId !== subjectId
        );
    }

    updateConstructorCounters();
    renderConstructorAvailableSubjects();
    renderConstructorSelectedSubjects();
}

function addAllSubjectsToConstructor() {
    const selectedIds = new Set(classConstructorState.selectedSubjects.map(s => s.subjectId));
    let nextOrder = classConstructorState.selectedSubjects.reduce(
        (max, item) => Math.max(max, Number(item.journalOrder) || 0), 0
    ) + 1;

    classConstructorState.allSubjects.forEach(subj => {
        if (!selectedIds.has(subj.id)) {
            classConstructorState.selectedSubjects.push({
                subjectId: subj.id,
                subjectName: subj.name,
                journalOrder: nextOrder++,
                teacherId: null,
                hasSubgroups: Boolean(classConstructorState.subgroupsBySubject[subj.id]?.length)
            });
        }
    });

    updateConstructorCounters();
    renderConstructorAvailableSubjects();
    renderConstructorSelectedSubjects();
}

function renumberConstructorSubjectsSequential() {
    classConstructorState.selectedSubjects.sort((a, b) => (a.journalOrder || 100) - (b.journalOrder || 100));
    classConstructorState.selectedSubjects.forEach((item, idx) => {
        item.journalOrder = idx + 1;
    });
    renderConstructorSelectedSubjects();
}

function moveConstructorSubject(index, direction) {
    const list = classConstructorState.selectedSubjects;
    const targetIdx = index + direction;
    if (targetIdx < 0 || targetIdx >= list.length) return;

    const temp = list[index];
    list[index] = list[targetIdx];
    list[targetIdx] = temp;

    list.forEach((item, idx) => {
        item.journalOrder = idx + 1;
    });
    renderConstructorSelectedSubjects();
}

function updateConstructorSubjectOrder(subjectId, rawVal) {
    const item = classConstructorState.selectedSubjects.find(s => s.subjectId === subjectId);
    if (!item) return;
    const parsed = parseInt(rawVal, 10);
    item.journalOrder = (!isNaN(parsed) && parsed > 0) ? parsed : 1;
    classConstructorState.selectedSubjects.sort((a, b) => (a.journalOrder || 100) - (b.journalOrder || 100));
    renderConstructorSelectedSubjects();
}

function updateConstructorSubjectTeacher(subjectId, rawTeacherId) {
    const item = classConstructorState.selectedSubjects.find(s => s.subjectId === subjectId);
    if (!item) return;
    item.teacherId = rawTeacherId ? Number(rawTeacherId) : null;
}

function renderConstructorSelectedSubjects() {
    const tbody = document.getElementById('ctorSelectedSubjectsBody');
    if (!tbody) return;

    classConstructorState.selectedSubjects.sort((a, b) => (a.journalOrder || 100) - (b.journalOrder || 100));

    if (classConstructorState.selectedSubjects.length === 0) {
        tbody.innerHTML = `
            <tr>
                <td colspan="4" class="text-center py-4 text-muted small">
                    Оберіть дисципліни зі списку ліворуч та вкажіть їх порядковий номер у журналі
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = classConstructorState.selectedSubjects.map((item, idx) => {
        const subList = classConstructorState.subgroupsBySubject[item.subjectId] || [];
        const hasSubs = item.hasSubgroups || subList.length > 0;

        const teacherOptions = ['<option value="">-- Не призначено --</option>']
            .concat(classConstructorState.allTeachers.map(tc => {
                const selected = item.teacherId === tc.id ? 'selected' : '';
                const label = tc.spec ? `${tc.name} (${tc.spec})` : tc.name;
                return `<option value="${tc.id}" ${selected}>${escapeHtmlSafe(label)}</option>`;
            })).join('');

        return `
            <tr>
                <td class="ps-3">
                    <div class="d-flex align-items-center gap-1">
                        <input type="number" min="1"
                               class="form-control form-control-sm text-center fw-bold tabular-nums"
                               style="width: 58px;"
                               value="${item.journalOrder}"
                               onchange="updateConstructorSubjectOrder(${item.subjectId}, this.value)">
                        <div class="btn-group-vertical btn-group-sm">
                            <button type="button" class="btn btn-light border py-0 px-1" ${idx === 0 ? 'disabled' : ''}
                                    onclick="moveConstructorSubject(${idx}, -1)" title="Вище">
                                <i class="fas fa-chevron-up" style="font-size: 0.65rem;"></i>
                            </button>
                            <button type="button" class="btn btn-light border py-0 px-1" ${idx === classConstructorState.selectedSubjects.length - 1 ? 'disabled' : ''}
                                    onclick="moveConstructorSubject(${idx}, 1)" title="Нижче">
                                <i class="fas fa-chevron-down" style="font-size: 0.65rem;"></i>
                            </button>
                        </div>
                    </div>
                </td>
                <td>
                    <div class="fw-semibold text-dark small">${escapeHtmlSafe(item.subjectName)}</div>
                    ${hasSubs ? `<span class="badge bg-info bg-opacity-10 text-info border border-info rounded-pill" style="font-size: 0.7rem;">Поділено на ${subList.length || 2} підгр.</span>` : ''}
                </td>
                <td>
                    ${hasSubs
                        ? '<span class="small text-muted fst-italic">Призначаються у підгрупах</span>'
                        : `<select class="form-select form-select-sm bg-light border-0" onchange="updateConstructorSubjectTeacher(${item.subjectId}, this.value)">${teacherOptions}</select>`
                    }
                </td>
                <td class="text-end pe-3">
                    <div class="d-inline-flex gap-1 align-items-center">
                        <button type="button"
                                class="btn btn-sm ${hasSubs ? 'btn-info text-white' : 'btn-outline-info'} rounded-pill px-2"
                                onclick="handleOpenSubgroupSplit(${item.subjectId})"
                                title="Поділити дисципліну на підгрупи">
                            <i class="fas fa-code-branch"></i>
                        </button>
                        <button type="button"
                                class="btn btn-sm btn-outline-danger rounded-circle"
                                onclick="toggleConstructorSubject(${item.subjectId}, false)"
                                title="Прибрати дисципліну">
                            <i class="fas fa-times"></i>
                        </button>
                    </div>
                </td>
            </tr>
        `;
    }).join('');
}

/* --- КРОК 3: Учні та форма навчання --- */

function renderConstructorAvailableStudents() {
    const container = document.getElementById('ctorAvailableStudentsList');
    const countBadge = document.getElementById('ctorAvailableStudentsCount');
    if (!container) return;

    const query = (document.getElementById('ctorStudentSearch')?.value || '').trim().toLowerCase();
    const selectedIds = new Set(classConstructorState.selectedStudents.map(s => s.studentId));

    const available = classConstructorState.allStudents.filter(st => {
        if (selectedIds.has(st.id)) return false;
        if (!query) return true;
        return st.name.toLowerCase().includes(query) || st.username.toLowerCase().includes(query);
    });

    if (countBadge) countBadge.textContent = available.length;

    if (available.length === 0) {
        container.innerHTML = '<div class="text-muted small text-center py-3">Усіх учнів додано або збігів не знайдено</div>';
        return;
    }

    container.innerHTML = available.map(st => `
        <div class="list-group-item d-flex justify-content-between align-items-center py-2 px-3 bg-white border-bottom">
            <div class="min-w-0 pe-2">
                <div class="small fw-semibold text-dark text-truncate">${escapeHtmlSafe(st.name)}</div>
                <div class="text-muted" style="font-size: 0.72rem;">${escapeHtmlSafe(st.username)}</div>
            </div>
            <button type="button" class="btn btn-sm btn-outline-primary rounded-pill px-2 flex-shrink-0"
                    onclick="addStudentToConstructor(${st.id})">
                <i class="fas fa-plus"></i>
            </button>
        </div>
    `).join('');
}

function addStudentToConstructor(studentId) {
    if (classConstructorState.selectedStudents.some(s => s.studentId === studentId)) return;
    const meta = classConstructorState.allStudents.find(s => s.id === studentId);
    if (!meta) return;

    classConstructorState.selectedStudents.push({
        studentId: meta.id,
        fullName: meta.name,
        username: meta.username,
        studyMode: 'ONSITE'
    });

    classConstructorState.selectedStudents.sort((a, b) => a.fullName.localeCompare(b.fullName, 'uk'));
    updateConstructorCounters();
    renderConstructorAvailableStudents();
    renderConstructorSelectedStudents();
}

function removeStudentFromConstructor(studentId) {
    classConstructorState.selectedStudents = classConstructorState.selectedStudents.filter(
        s => s.studentId !== studentId
    );
    updateConstructorCounters();
    renderConstructorAvailableStudents();
    renderConstructorSelectedStudents();
}

function setConstructorStudentMode(studentId, mode) {
    const item = classConstructorState.selectedStudents.find(s => s.studentId === studentId);
    if (!item) return;
    item.studyMode = mode === 'INDIVIDUAL' ? 'INDIVIDUAL' : 'ONSITE';
    updateConstructorCounters();
    renderConstructorSelectedStudents();
}

function renderConstructorSelectedStudents() {
    const tbody = document.getElementById('ctorSelectedStudentsBody');
    if (!tbody) return;

    classConstructorState.selectedStudents.sort((a, b) => a.fullName.localeCompare(b.fullName, 'uk'));

    if (classConstructorState.selectedStudents.length === 0) {
        tbody.innerHTML = `
            <tr>
                <td colspan="4" class="text-center py-4 text-muted small">
                    Додайте учнів зі списку ліворуч та вкажіть їхню форму навчання (очна або індивідуальна)
                </td>
            </tr>
        `;
        return;
    }

    tbody.innerHTML = classConstructorState.selectedStudents.map((st, idx) => {
        const isIndividual = st.studyMode === 'INDIVIDUAL';
        return `
            <tr class="${isIndividual ? 'table-warning bg-opacity-25' : ''}">
                <td class="ps-3 text-muted small tabular-nums">${idx + 1}</td>
                <td>
                    <div class="fw-semibold text-dark small">${escapeHtmlSafe(st.fullName)}</div>
                    <div class="text-muted" style="font-size: 0.72rem;">
                        ${isIndividual
                            ? '<i class="fas fa-eye-slash text-warning me-1"></i>Приховано із журналу класу'
                            : '<i class="fas fa-eye text-success me-1"></i>Відображається в журналі'}
                    </div>
                </td>
                <td>
                    <div class="btn-group btn-group-sm w-100" role="group">
                        <button type="button"
                                class="btn ${!isIndividual ? 'btn-success' : 'btn-outline-secondary'}"
                                onclick="setConstructorStudentMode(${st.studentId}, 'ONSITE')">
                            Очна
                        </button>
                        <button type="button"
                                class="btn ${isIndividual ? 'btn-warning text-dark fw-semibold' : 'btn-outline-secondary'}"
                                onclick="setConstructorStudentMode(${st.studentId}, 'INDIVIDUAL')">
                            Індивідуальна
                        </button>
                    </div>
                </td>
                <td class="text-end pe-3">
                    <button type="button" class="btn btn-sm btn-outline-danger rounded-circle"
                            onclick="removeStudentFromConstructor(${st.studentId})"
                            title="Вилучити з класу">
                        <i class="fas fa-times"></i>
                    </button>
                </td>
            </tr>
        `;
    }).join('');
}

/* --- Збереження класу --- */

async function saveClassConstructor(keepOpenForSubgroups = false) {
    showConstructorAlert(null);

    const name = (document.getElementById('ctorGroupName')?.value || '').trim();
    const groupType = document.getElementById('ctorGroupType')?.value || 'CLASS';
    const academicYear = (document.getElementById('ctorAcademicYear')?.value || '2026-2027').trim();
    const curatorVal = document.getElementById('ctorCuratorId')?.value || '';

    if (!name) {
        switchConstructorStep(1);
        showConstructorAlert('Вкажіть назву класу або групи.');
        return null;
    }

    const payload = {
        groupId: classConstructorState.groupId,
        name,
        groupType,
        academicYear,
        curatorId: curatorVal ? Number(curatorVal) : null,
        subjects: classConstructorState.selectedSubjects.map(s => ({
            subjectId: s.subjectId,
            journalOrder: Number(s.journalOrder) || 100,
            teacherId: s.teacherId || null
        })),
        students: classConstructorState.selectedStudents.map((st, idx) => ({
            studentId: st.studentId,
            studyMode: st.studyMode || 'ONSITE',
            journalIndex: idx + 1
        }))
    };

    const saveBtn = document.getElementById('ctorSaveBtn');
    if (saveBtn) saveBtn.disabled = true;

    try {
        const resp = await fetch('/admin/api/classes/save', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await resp.json();
        if (!resp.ok) {
            showConstructorAlert(data.error || 'Помилка збереження класу.');
            return null;
        }

        classConstructorState.groupId = data.groupId;

        if (keepOpenForSubgroups) {
            return data.groupId;
        }

        window.location.href = '/admin/dashboard?activeTab=groups';
        return data.groupId;
    } catch (e) {
        showConstructorAlert('Помилка мережі при збереженні класу.');
        return null;
    } finally {
        if (saveBtn) saveBtn.disabled = false;
    }
}

/* ==================== МОДАЛЬНЕ ВІКНО ПОДІЛУ НА ПІДГРУПИ ==================== */

async function handleOpenSubgroupSplit(subjectId) {
    if (!classConstructorState.groupId) {
        const savedId = await saveClassConstructor(true);
        if (!savedId) return;
    }

    const onsiteStudents = classConstructorState.selectedStudents
        .filter(st => st.studyMode !== 'INDIVIDUAL')
        .map(st => ({ studentId: st.studentId, fullName: st.fullName }));

    if (onsiteStudents.length < 2) {
        showConstructorAlert('Для поділу на підгрупи у класі має бути щонайменше 2 учні з очною формою навчання (Крок 3).');
        return;
    }

    const subj = classConstructorState.selectedSubjects.find(s => s.subjectId === subjectId);
    const parentName = (document.getElementById('ctorGroupName')?.value || 'Клас').trim();

    subgroupSplitState.parentGroupId = classConstructorState.groupId;
    subgroupSplitState.parentGroupName = parentName;
    subgroupSplitState.subjectId = subjectId;
    subgroupSplitState.subjectName = subj ? subj.subjectName : 'Дисципліна';
    subgroupSplitState.journalOrder = subj ? (subj.journalOrder || 100) : 100;
    subgroupSplitState.onsiteStudents = onsiteStudents;

    const existingSubs = classConstructorState.subgroupsBySubject[subjectId];
    if (existingSubs && existingSubs.length >= 2) {
        subgroupSplitState.subgroups = existingSubs.map(sub => ({
            subgroupId: sub.subgroupId || null,
            name: sub.name || '',
            teacherId: sub.teacherId || null,
            studentIds: [...(sub.studentIds || [])]
        }));
    } else {
        autoDistributeSubgroups(2, false);
    }

    document.getElementById('subSplitModalTitle').textContent = `Підгрупи: ${subgroupSplitState.subjectName}`;
    document.getElementById('subSplitModalSubtitle').textContent =
        `Клас «${parentName}» • Очних учнів для розподілу: ${onsiteStudents.length}`;

    populateCopySubgroupsDropdown();
    renderSubgroupSplitCards();

    const alertBox = document.getElementById('subSplitAlertBox');
    if (alertBox) alertBox.classList.add('d-none');

    bootstrap.Modal.getOrCreateInstance(document.getElementById('subgroupSplitModal')).show();
}

function populateCopySubgroupsDropdown() {
    const select = document.getElementById('subSplitCopySourceSelect');
    const wrapper = document.getElementById('subSplitCopyWrapper');
    if (!select || !wrapper) return;

    const otherSubjectsWithSubs = classConstructorState.selectedSubjects.filter(s =>
        s.subjectId !== subgroupSplitState.subjectId &&
        classConstructorState.subgroupsBySubject[s.subjectId]?.length >= 2
    );

    if (otherSubjectsWithSubs.length === 0) {
        wrapper.classList.add('d-none');
        return;
    }

    wrapper.classList.remove('d-none');
    select.innerHTML = ['<option value="">Копіювати склад з предмета...</option>']
        .concat(otherSubjectsWithSubs.map(s =>
            `<option value="${s.subjectId}">${escapeHtmlSafe(s.subjectName)}</option>`
        )).join('');
}

function copySubgroupsFromSelectedSubject() {
    const sourceSubjectId = Number(document.getElementById('subSplitCopySourceSelect')?.value);
    if (!sourceSubjectId) return;

    const sourceSubs = classConstructorState.subgroupsBySubject[sourceSubjectId];
    if (!sourceSubs || sourceSubs.length < 2) return;

    const allowedIds = new Set(subgroupSplitState.onsiteStudents.map(s => s.studentId));

    subgroupSplitState.subgroups = sourceSubs.map((src, idx) => ({
        subgroupId: subgroupSplitState.subgroups[idx]?.subgroupId || null,
        name: `${subgroupSplitState.parentGroupName} — ${subgroupSplitState.subjectName} (Підгрупа ${idx + 1})`,
        teacherId: subgroupSplitState.subgroups[idx]?.teacherId || null,
        studentIds: (src.studentIds || []).filter(id => allowedIds.has(id))
    }));

    renderSubgroupSplitCards();
}

function autoDistributeSubgroups(partsCount = 2, shouldRender = true) {
    const sorted = [...subgroupSplitState.onsiteStudents].sort((a, b) =>
        a.fullName.localeCompare(b.fullName, 'uk')
    );
    const total = sorted.length;
    const baseSize = Math.floor(total / partsCount);
    const remainder = total % partsCount;

    const newSubgroups = [];
    let cursor = 0;

    for (let i = 0; i < partsCount; i++) {
        const size = baseSize + (i < remainder ? 1 : 0);
        const chunk = sorted.slice(cursor, cursor + size).map(s => s.studentId);
        cursor += size;

        const existing = subgroupSplitState.subgroups[i];
        newSubgroups.push({
            subgroupId: existing ? existing.subgroupId : null,
            name: `${subgroupSplitState.parentGroupName} — ${subgroupSplitState.subjectName} (Підгрупа ${i + 1})`,
            teacherId: existing ? existing.teacherId : null,
            studentIds: chunk
        });
    }

    subgroupSplitState.subgroups = newSubgroups;
    if (shouldRender) {
        renderSubgroupSplitCards();
    }
}

function assignStudentToSubgroup(studentId, targetSubIdx) {
    subgroupSplitState.subgroups.forEach((sub, idx) => {
        sub.studentIds = sub.studentIds.filter(id => id !== studentId);
        if (idx === targetSubIdx) {
            sub.studentIds.push(studentId);
        }
    });
    renderSubgroupSplitCards();
}

function renderSubgroupSplitCards() {
    const container = document.getElementById('subSplitCardsContainer');
    const warnBox = document.getElementById('subSplitUnassignedWarning');
    if (!container) return;

    const colClass = subgroupSplitState.subgroups.length === 3 ? 'col-lg-4' : 'col-lg-6';
    const assignedSet = new Set(subgroupSplitState.subgroups.flatMap(s => s.studentIds));
    const unassigned = subgroupSplitState.onsiteStudents.filter(st => !assignedSet.has(st.studentId));

    if (warnBox) {
        if (unassigned.length > 0) {
            warnBox.classList.remove('d-none');
            warnBox.innerHTML = `<i class="fas fa-exclamation-triangle me-1"></i> Не розподілено учнів: <strong>${unassigned.length}</strong> (${unassigned.map(u => escapeHtmlSafe(u.fullName)).join(', ')})`;
        } else {
            warnBox.classList.add('d-none');
        }
    }

    container.innerHTML = subgroupSplitState.subgroups.map((sub, subIdx) => {
        const teacherOptions = ['<option value="">-- Оберіть вчителя --</option>']
            .concat(classConstructorState.allTeachers.map(tc => {
                const selected = sub.teacherId === tc.id ? 'selected' : '';
                return `<option value="${tc.id}" ${selected}>${escapeHtmlSafe(tc.name)}</option>`;
            })).join('');

        const studentsHtml = subgroupSplitState.onsiteStudents.map(st => {
            const inThisSub = sub.studentIds.includes(st.studentId);
            return `
                <label class="list-group-item d-flex justify-content-between align-items-center py-2 px-3 ${inThisSub ? 'bg-primary bg-opacity-10' : 'bg-white'}" style="cursor: pointer;">
                    <span class="small ${inThisSub ? 'fw-bold text-primary' : 'text-muted'}">${escapeHtmlSafe(st.fullName)}</span>
                    <input type="radio" class="form-check-input mt-0"
                           name="sub_assign_${st.studentId}"
                           ${inThisSub ? 'checked' : ''}
                           onchange="assignStudentToSubgroup(${st.studentId}, ${subIdx})">
                </label>
            `;
        }).join('');

        return `
            <div class="${colClass}">
                <div class="border rounded-4 p-3 h-100 bg-white shadow-sm">
                    <div class="d-flex justify-content-between align-items-center mb-2">
                        <span class="badge bg-primary rounded-pill">Підгрупа ${subIdx + 1}</span>
                        <span class="small text-muted tabular-nums">Учнів: <strong>${sub.studentIds.length}</strong></span>
                    </div>
                    <div class="mb-2">
                        <input type="text" class="form-control form-control-sm bg-light border-0 fw-semibold"
                               value="${escapeHtmlSafe(sub.name)}"
                               onchange="subgroupSplitState.subgroups[${subIdx}].name = this.value">
                    </div>
                    <div class="mb-3">
                        <select class="form-select form-select-sm bg-light border-0"
                                onchange="subgroupSplitState.subgroups[${subIdx}].teacherId = this.value ? Number(this.value) : null">
                            ${teacherOptions}
                        </select>
                    </div>
                    <div class="list-group list-group-flush border rounded-3 overflow-auto" style="max-height: 260px;">
                        ${studentsHtml}
                    </div>
                </div>
            </div>
        `;
    }).join('');
}

async function saveSubgroupsSplit() {
    const alertBox = document.getElementById('subSplitAlertBox');
    if (alertBox) alertBox.classList.add('d-none');

    const payload = {
        parentGroupId: subgroupSplitState.parentGroupId,
        subjectId: subgroupSplitState.subjectId,
        journalOrder: subgroupSplitState.journalOrder,
        subgroups: subgroupSplitState.subgroups.map(sub => ({
            subgroupId: sub.subgroupId,
            name: sub.name,
            teacherId: sub.teacherId,
            studentIds: sub.studentIds
        }))
    };

    try {
        const resp = await fetch(`/admin/api/classes/${subgroupSplitState.parentGroupId}/subgroups`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await resp.json();
        if (!resp.ok) {
            if (alertBox) {
                alertBox.textContent = data.error || 'Помилка збереження підгруп.';
                alertBox.classList.remove('d-none');
            }
            return;
        }

        classConstructorState.subgroupsBySubject[subgroupSplitState.subjectId] = subgroupSplitState.subgroups;
        const subj = classConstructorState.selectedSubjects.find(s => s.subjectId === subgroupSplitState.subjectId);
        if (subj) {
            subj.hasSubgroups = true;
            subj.teacherId = null;
        }

        renderConstructorSelectedSubjects();
        bootstrap.Modal.getInstance(document.getElementById('subgroupSplitModal'))?.hide();
    } catch (e) {
        if (alertBox) {
            alertBox.textContent = 'Помилка з’єднання із сервером.';
            alertBox.classList.remove('d-none');
        }
    }
}

// =========================================================================
// КОНТРОЛЬ ЕЛЕКТРОННИХ ЖУРНАЛІВ ТА АДМІН-КОРИГУВАННЯ
// =========================================================================

let gbFiltersInitialized = false;

async function loadAdminGradebooks() {
    const tbody = document.getElementById('gbAuditTableBody');
    if (!tbody) return;

    const termId = document.getElementById('gbFilterTerm')?.value || '';
    const teacherId = document.getElementById('gbFilterTeacher')?.value || '';
    const groupId = document.getElementById('gbFilterGroup')?.value || '';
    const status = document.getElementById('gbFilterStatus')?.value || '';

    const params = new URLSearchParams();
    if (termId) params.append('termId', termId);
    if (teacherId) params.append('teacherId', teacherId);
    if (groupId) params.append('groupId', groupId);
    if (status) params.append('status', status);

    try {
        const resp = await fetch('/admin/api/gradebooks?' + params.toString());
        const data = await resp.json();
        if (!resp.ok || !data.ok) {
            tbody.innerHTML = '<tr><td colspan="9" class="text-center py-4 text-danger">Не вдалося завантажити реєстр журналів</td></tr>';
            return;
        }

        if (!gbFiltersInitialized) {
            const termSel = document.getElementById('gbFilterTerm');
            if (termSel && data.terms) {
                termSel.innerHTML = data.terms.map(t =>
                    `<option value="${t.id}" ${t.id === data.selectedTermId ? 'selected' : ''}>${escapeHtmlGb(t.name)}</option>`
                ).join('');
            }
            const teacherSel = document.getElementById('gbFilterTeacher');
            if (teacherSel && data.teachers) {
                teacherSel.innerHTML = '<option value="">Усі вчителі</option>' + data.teachers.map(t =>
                    `<option value="${t.id}">${escapeHtmlGb(t.name)}</option>`
                ).join('');
            }
            const groupSel = document.getElementById('gbFilterGroup');
            if (groupSel && data.groups) {
                groupSel.innerHTML = '<option value="">Усі класи</option>' + data.groups.map(g =>
                    `<option value="${g.id}">${escapeHtmlGb(g.name)}</option>`
                ).join('');
            }
            gbFiltersInitialized = true;
        }

        const st = data.stats || {};
        document.getElementById('gbStatTotal').innerText = st.totalJournals ?? 0;
        document.getElementById('gbStatLessons').innerText = st.totalConductedLessons ?? 0;
        document.getElementById('gbStatOk').innerText = st.okJournals ?? 0;
        document.getElementById('gbStatPct').innerText = (st.overallCompletionPct ?? 0) + '%';
        document.getElementById('gbStatWarning').innerText = st.attentionJournals ?? 0;
        document.getElementById('gbStatEmpty').innerText = st.emptyJournals ?? 0;

        const rows = data.rows || [];
        document.getElementById('gbFilteredCount').innerText = rows.length;

        if (rows.length === 0) {
            tbody.innerHTML = '<tr><td colspan="9" class="text-center py-4 text-muted">За обраними параметрами журналів не знайдено</td></tr>';
            return;
        }

        const activeTermId = data.selectedTermId || '';
        tbody.innerHTML = rows.map(r => {
            const barClass = r.topicPct >= 80 ? 'bg-success' : (r.topicPct > 0 ? 'bg-warning' : 'bg-secondary');
            let statusBadge = '<span class="badge bg-danger bg-opacity-10 text-danger border border-danger rounded-pill px-2.5">Не розпочато</span>';
            if (r.status === 'OK') {
                statusBadge = '<span class="badge bg-success bg-opacity-10 text-success border border-success rounded-pill px-2.5">Заповнено</span>';
            } else if (r.status === 'WARNING') {
                statusBadge = '<span class="badge bg-warning bg-opacity-25 text-dark border border-warning rounded-pill px-2.5">Потребує уваги</span>';
            }

            const plannedCount = r.plannedSessionsCount ?? 0;
            const plannedBadgeClass = plannedCount > 0
                ? 'bg-info bg-opacity-10 text-info border border-info border-opacity-25'
                : 'bg-light text-muted border';

            return `
                <tr>
                    <td class="ps-4 fw-bold text-dark">${escapeHtmlGb(r.targetName)}</td>
                    <td class="fw-medium text-primary">${escapeHtmlGb(r.subjectName)}</td>
                    <td class="small text-muted">${escapeHtmlGb(r.teacherName)}</td>
                    <td class="text-center small tabular-nums text-nowrap">
                        <span class="badge bg-light text-dark border" title="Тем у КТП / Проведено занять">${r.planItemsCount} / <strong>${r.sessionsCount}</strong></span>
                        <span class="badge ${plannedBadgeClass} ms-1" title="Заплановано колонок у журналі">+${plannedCount} запл.</span>
                    </td>
                    <td>
                        <div class="d-flex justify-content-between small mb-1 tabular-nums">
                            <span>${r.topicsFilled} з ${r.sessionsCount}</span>
                            <strong>${r.topicPct}%</strong>
                        </div>
                        <div class="progress" style="height: 6px;">
                            <div class="progress-bar ${barClass}" style="width: ${r.topicPct}%"></div>
                        </div>
                    </td>
                    <td class="text-center small tabular-nums">
                        ${r.gradesCount} <span class="text-muted">/</span>
                        <span class="badge bg-primary bg-opacity-10 text-primary">${r.summaryCols}</span>
                    </td>
                    <td class="text-center small text-muted tabular-nums">${escapeHtmlGb(r.lastLessonDate)}</td>
                    <td class="text-center">${statusBadge}</td>
                    <td class="text-end pe-4 text-nowrap">
                        <button type="button" class="btn btn-sm btn-primary rounded-pill px-3 fw-bold me-1"
                                onclick="openAdminGradebookModal(${r.enrollmentId})">
                            <i class="fas fa-search me-1"></i> Перевірити
                        </button>
                        <a href="/admin/gradebooks/${r.enrollmentId}/print?termId=${activeTermId}"
                           target="_blank" class="btn btn-sm btn-outline-secondary rounded-pill px-2.5" title="Друк / PDF">
                            <i class="fas fa-print"></i>
                        </a>
                    </td>
                </tr>
            `;
        }).join('');
    } catch (err) {
        tbody.innerHTML = '<tr><td colspan="9" class="text-center py-4 text-danger">Помилка з’єднання із сервером</td></tr>';
    }
}

function resetAdminGradebookFilters() {
    if (document.getElementById('gbFilterTeacher')) document.getElementById('gbFilterTeacher').value = '';
    if (document.getElementById('gbFilterGroup')) document.getElementById('gbFilterGroup').value = '';
    if (document.getElementById('gbFilterStatus')) document.getElementById('gbFilterStatus').value = '';
    loadAdminGradebooks();
}

async function openAdminGradebookModal(enrollmentId) {
    const termId = document.getElementById('gbFilterTerm')?.value || '';
    const params = termId ? `?termId=${termId}` : '';

    const resp = await fetch(`/admin/api/gradebooks/${enrollmentId}${params}`);
    const data = await resp.json();
    if (!resp.ok || !data.ok) {
        alert('Не вдалося завантажити вміст журналу');
        return;
    }

    document.getElementById('gbModalTitle').innerText = data.title || 'Журнал';
    document.getElementById('gbModalSubtitle').innerText = data.subtitle || '';
    document.getElementById('gbModalPrintLink').href = `/admin/gradebooks/${enrollmentId}/print?termId=${data.selectedTermId || ''}`;

    const sessions = data.sessions || [];
    const students = data.students || [];
    const cells = data.cells || {};

    if (sessions.length === 0) {
        document.getElementById('gbModalMatrixContainer').innerHTML = '<div class="p-4 text-center text-muted">У цьому семестрі колонок занять ще немає.</div>';
        document.getElementById('gbModalSessionsContainer').innerHTML = '<div class="p-4 text-center text-muted">Записів немає.</div>';
    } else {
        let headCols = sessions.map(s => {
            const isPlanned = s.isPlanned === true;
            const colHighlightClass = [
                s.isSummary ? 'bg-primary bg-opacity-10' : '',
                isPlanned ? 'gb-col-planned' : ''
            ].filter(Boolean).join(' ');
            const colTitle = (s.topic || 'Без теми') + (isPlanned ? ' (Заплановано)' : '');

            return `
                <th class="text-center ${colHighlightClass}" style="min-width: 58px;" title="${escapeHtmlGb(colTitle)}">
                    <div class="small fw-bold ${isPlanned ? 'text-info-emphasis' : ''}">${escapeHtmlGb(s.shortDate)}</div>
                    <span class="badge bg-${escapeHtmlGb(s.badgeColor)} bg-opacity-10 text-${escapeHtmlGb(s.badgeColor)}" style="font-size: 0.62rem;">${escapeHtmlGb(s.typeShort)}</span>
                    ${isPlanned ? '<div class="text-info fw-semibold" style="font-size: 0.58rem; line-height: 1.1; margin-top: 2px;">план</div>' : ''}
                </th>
            `;
        }).join('');

        let bodyRows = students.map((st, idx) => {
            let gradeCells = sessions.map(s => {
                const isPlanned = s.isPlanned === true;
                const val = cells[`${st.id}_${s.id}`] || '';
                const isAbs = val === 'Н' || val === 'ХВ' || val === 'ПП';
                const colHighlightClass = [
                    s.isSummary ? 'bg-primary bg-opacity-10' : '',
                    isPlanned ? 'gb-col-planned' : ''
                ].filter(Boolean).join(' ');
                const btnClass = isAbs
                    ? 'text-danger bg-danger bg-opacity-10'
                    : (isPlanned ? 'bg-transparent border border-info border-opacity-25 text-dark' : 'btn-light border-0');

                return `
                    <td class="text-center p-1 ${colHighlightClass}">
                        <button type="button"
                                class="btn btn-sm w-100 fw-bold ${btnClass}"
                                style="height: 32px; min-width: 42px;"
                                onclick="openAdminCellOverride(${enrollmentId}, ${s.id}, ${st.id}, '${escapeJsAttr(st.fullName)}', '${escapeJsAttr(s.fullDate)}', '${escapeJsAttr(val)}')">
                            ${escapeHtmlGb(val)}
                        </button>
                    </td>
                `;
            }).join('');

            return `
                <tr>
                    <td class="text-center text-muted small">${idx + 1}</td>
                    <td class="fw-medium text-nowrap">${escapeHtmlGb(st.fullName)}</td>
                    ${gradeCells}
                    <td class="text-center fw-bold text-primary">${escapeHtmlGb(st.avg)}</td>
                    <td class="text-center small text-muted">${st.attPct}%</td>
                </tr>
            `;
        }).join('');

        document.getElementById('gbModalMatrixContainer').innerHTML = `
            <table class="table table-bordered table-sm align-middle mb-0">
                <thead class="bg-light">
                    <tr>
                        <th class="text-center" style="width: 38px;">№</th>
                        <th style="min-width: 200px;">Учень</th>
                        ${headCols}
                        <th class="text-center">Сер.</th>
                        <th class="text-center">Відв.</th>
                    </tr>
                </thead>
                <tbody>${bodyRows}</tbody>
            </table>
        `;

        let sessionRows = sessions.map((s, idx) => {
            const isPlanned = s.isPlanned === true;
            return `
                <tr class="${isPlanned ? 'gb-row-planned' : ''}">
                    <td class="text-center text-muted small">${idx + 1}</td>
                    <td class="small fw-semibold text-nowrap">
                        ${escapeHtmlGb(s.fullDate)}
                        ${isPlanned ? '<span class="badge bg-info bg-opacity-10 text-info border border-info border-opacity-25 ms-1">Заплановано</span>' : ''}
                    </td>
                    <td><span class="badge bg-${escapeHtmlGb(s.badgeColor)} bg-opacity-10 text-${escapeHtmlGb(s.badgeColor)}">${escapeHtmlGb(s.typeName)}</span></td>
                    <td class="${s.topic ? '' : 'text-danger fst-italic'}">${escapeHtmlGb(s.topic || 'Тему не заповнено')}</td>
                    <td class="small text-muted">${escapeHtmlGb(s.homework || '—')}</td>
                    <td class="small text-muted">${escapeHtmlGb(s.conductedBy)}</td>
                </tr>
            `;
        }).join('');

        document.getElementById('gbModalSessionsContainer').innerHTML = `
            <table class="table table-hover table-sm align-middle mb-0">
                <thead class="bg-light">
                    <tr>
                        <th class="text-center" style="width: 40px;">№</th>
                        <th style="width: 170px;">Дата</th>
                        <th style="width: 160px;">Вид заняття</th>
                        <th>Тема уроку</th>
                        <th style="width: 28%;">Домашнє завдання</th>
                        <th style="width: 170px;">Провів</th>
                    </tr>
                </thead>
                <tbody>${sessionRows}</tbody>
            </table>
        `;
    }

    bootstrap.Modal.getOrCreateInstance(document.getElementById('adminInspectGradebookModal')).show();
}

function openAdminCellOverride(enrollmentId, sessionId, studentId, studentName, dateStr, currentVal) {
    document.getElementById('ovEnrollmentId').value = enrollmentId;
    document.getElementById('ovSessionId').value = sessionId;
    document.getElementById('ovStudentId').value = studentId;
    document.getElementById('ovStudentName').innerText = studentName;
    document.getElementById('ovDateStr').innerText = dateStr;
    document.getElementById('ovOldValue').innerText = currentVal || 'порожньо';
    document.getElementById('ovNewValue').value = currentVal || '';
    document.getElementById('ovReason').value = '';
    document.getElementById('ovErrorAlert').classList.add('d-none');

    bootstrap.Modal.getOrCreateInstance(document.getElementById('adminCellOverrideModal')).show();
}

async function submitAdminCellOverride() {
    const errBox = document.getElementById('ovErrorAlert');
    errBox.classList.add('d-none');

    const enrollmentId = Number(document.getElementById('ovEnrollmentId').value);
    const payload = {
        sessionId: Number(document.getElementById('ovSessionId').value),
        studentId: Number(document.getElementById('ovStudentId').value),
        value: document.getElementById('ovNewValue').value.trim(),
        reason: document.getElementById('ovReason').value.trim()
    };

    try {
        const resp = await fetch('/admin/api/gradebooks/record/override', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const data = await resp.json();
        if (!resp.ok || !data.ok) {
            errBox.innerText = data.error || 'Помилка збереження';
            errBox.classList.remove('d-none');
            return;
        }
        bootstrap.Modal.getInstance(document.getElementById('adminCellOverrideModal'))?.hide();
        await openAdminGradebookModal(enrollmentId);
        await loadAdminGradebooks();
    } catch (e) {
        errBox.innerText = 'Помилка з’єднання із сервером';
        errBox.classList.remove('d-none');
    }
}

function escapeHtmlGb(str) {
    if (str === null || str === undefined) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

function escapeJsAttr(str) {
    if (str === null || str === undefined) return '';
    return String(str).replace(/\\/g, '\\\\').replace(/'/g, "\\'");
}