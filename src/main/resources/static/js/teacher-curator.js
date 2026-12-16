(function () {
    'use strict';

    const MAX_GRADE = Number(document.body?.dataset?.maxGrade) || 12;
    let curatorNoticeTimer = null;

    function showCuratorInlineNotice(message) {
        const box = document.getElementById('curatorInlineNotice');
        const text = document.getElementById('curatorInlineNoticeText');
        if (!box || !text) return;
        text.textContent = message;
        box.classList.remove('d-none');
        box.classList.add('d-flex');
        box.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
        clearTimeout(curatorNoticeTimer);
        curatorNoticeTimer = setTimeout(hideCuratorInlineNotice, 4500);
    }

    function hideCuratorInlineNotice() {
        const box = document.getElementById('curatorInlineNotice');
        if (!box) return;
        box.classList.add('d-none');
        box.classList.remove('d-flex');
    }

    function formatStudentLastNameFirst(rawName) {
        const raw = (rawName || '').trim().replace(/\s+/g, ' ');
        if (!raw) return '';
        const parts = raw.split(' ');
        let lastName = '';
        let restName = '';

        if (parts.length === 2) {
            lastName = parts[1];
            restName = parts[0];
        } else if (parts.length >= 3) {
            const endsWithPatronymic = /(ович|івна|ївна|йович)$/i.test(parts[parts.length - 1]);
            if (endsWithPatronymic) {
                lastName = parts[0];
                restName = parts.slice(1).join(' ');
            } else {
                lastName = parts[parts.length - 1];
                restName = parts.slice(0, -1).join(' ');
            }
        } else {
            lastName = raw;
        }

        return restName ? (lastName + ' ' + restName) : lastName;
    }

    function updateCuratorScrollState() {
        const wrapper = document.getElementById('curatorSummaryWrapper');
        if (!wrapper) return;
        const canScrollLeft = wrapper.scrollLeft > 4;
        const canScrollRight = wrapper.scrollLeft + wrapper.clientWidth < wrapper.scrollWidth - 4;
        wrapper.classList.toggle('is-scrolled-left', canScrollLeft);
        wrapper.classList.toggle('is-scrolled-right', canScrollRight);

        const leftBtn = document.getElementById('curatorScrollLeftBtn');
        const rightBtn = document.getElementById('curatorScrollRightBtn');
        if (leftBtn) leftBtn.disabled = !canScrollLeft;
        if (rightBtn) rightBtn.disabled = !canScrollRight;
    }

    function scrollCuratorMatrixBy(offset) {
        const wrapper = document.getElementById('curatorSummaryWrapper');
        if (!wrapper) return;
        wrapper.scrollBy({ left: offset, behavior: 'smooth' });
    }

    function styleCuratorGradeCells() {
        document.querySelectorAll('.js-curator-grade').forEach(el => {
            const val = (el.textContent || '').trim().toUpperCase();
            el.classList.remove('gb-val-high', 'gb-val-good', 'gb-val-mid', 'gb-val-low');
            if (!val) return;
            if (val === 'В' || val === 'ЗАР') { el.classList.add('gb-val-high'); return; }
            if (val === 'Д' || val === 'ЗВ') { el.classList.add('gb-val-good'); return; }
            if (val === 'С' || val === 'Н/А') { el.classList.add('gb-val-mid'); return; }
            if (val === 'П') { el.classList.add('gb-val-low'); return; }

            const num = Number(val.replace(',', '.'));
            if (!isNaN(num) && num > 0) {
                const ratio = (num * 100) / MAX_GRADE;
                if (ratio >= 80) el.classList.add('gb-val-high');
                else if (ratio >= 58) el.classList.add('gb-val-good');
                else if (ratio >= 33) el.classList.add('gb-val-mid');
                else el.classList.add('gb-val-low');
            }
        });
    }

    function initCuratorSummarySorting() {
        const tbody = document.getElementById('curatorSummaryBody');
        if (!tbody) return;

        const rows = Array.from(tbody.querySelectorAll('tr'));
        rows.forEach(row => {
            const nameEl = row.querySelector('.js-summary-student-name');
            if (!nameEl) return;

            const formattedName = formatStudentLastNameFirst(nameEl.textContent);
            nameEl.textContent = formattedName;
            nameEl.title = formattedName;
            row.dataset.sortKey = formattedName.toLowerCase();
        });

        rows.sort((a, b) => (a.dataset.sortKey || '').localeCompare(b.dataset.sortKey || '', 'uk', { sensitivity: 'base' }));

        rows.forEach((row, index) => {
            const idxCell = row.querySelector('.js-summary-index');
            if (idxCell) idxCell.textContent = String(index + 1);
            tbody.appendChild(row);
        });
    }

    function initCuratorCardsSorting() {
        const tbody = document.getElementById('curatorCardsBody');
        if (!tbody) return;

        const rows = Array.from(tbody.querySelectorAll('tr'));
        rows.forEach(row => {
            const nameEl = row.querySelector('.js-card-student-name');
            if (!nameEl) return;

            const formattedName = formatStudentLastNameFirst(nameEl.textContent);
            nameEl.textContent = formattedName;
            row.dataset.sortKey = formattedName.toLowerCase();

            const editBtn = row.querySelector('.js-edit-card-btn');
            if (editBtn) {
                editBtn.dataset.student = formattedName;
            }
        });

        rows.sort((a, b) => (a.dataset.sortKey || '').localeCompare(b.dataset.sortKey || '', 'uk', { sensitivity: 'base' }));
        rows.forEach(row => tbody.appendChild(row));
    }

    function initCuratorAttendanceSorting() {
        document.querySelectorAll('.js-att-student-name').forEach(el => {
            el.textContent = formatStudentLastNameFirst(el.textContent);
        });

        const select = document.getElementById('attStudentSelect');
        if (!select) return;
        const options = Array.from(select.options);
        if (options.length <= 1) return;

        const firstOption = options[0];
        const studentOptions = options.slice(1);
        studentOptions.forEach(opt => {
            opt.textContent = formatStudentLastNameFirst(opt.textContent);
        });
        studentOptions.sort((a, b) => a.textContent.localeCompare(b.textContent, 'uk', { sensitivity: 'base' }));

        select.innerHTML = '';
        select.appendChild(firstOption);
        studentOptions.forEach(opt => select.appendChild(opt));
    }

    function initDecisionComboboxes() {
        document.querySelectorAll('.js-decision-combobox').forEach(box => {
            const input = box.querySelector('input[type="text"]');
            const toggleBtn = box.querySelector('.js-decision-toggle');
            const menu = box.querySelector('.js-decision-menu');
            const items = Array.from(box.querySelectorAll('.decision-dropdown-item'));

            if (!input || !toggleBtn || !menu) return;

            function syncSelectedHighlight() {
                const currentVal = (input.value || '').trim();
                items.forEach(item => {
                    item.classList.toggle('is-selected', item.dataset.value === currentVal);
                });
            }

            function openMenu() {
                document.querySelectorAll('.js-decision-menu').forEach(m => {
                    if (m !== menu) m.classList.add('d-none');
                });
                document.querySelectorAll('.js-decision-toggle').forEach(b => {
                    if (b !== toggleBtn) b.classList.remove('active');
                });
                syncSelectedHighlight();
                menu.classList.remove('d-none');
                toggleBtn.classList.add('active');
            }

            function closeMenu() {
                menu.classList.add('d-none');
                toggleBtn.classList.remove('active');
            }

            toggleBtn.addEventListener('click', (e) => {
                e.preventDefault();
                e.stopPropagation();
                if (menu.classList.contains('d-none')) {
                    openMenu();
                    input.focus();
                } else {
                    closeMenu();
                }
            });

            input.addEventListener('focus', () => {
                openMenu();
            });

            input.addEventListener('input', () => {
                syncSelectedHighlight();
            });

            items.forEach(item => {
                item.addEventListener('click', (e) => {
                    e.preventDefault();
                    e.stopPropagation();
                    input.value = item.dataset.value || '';
                    syncSelectedHighlight();
                    closeMenu();
                    input.focus();
                });
            });

            document.addEventListener('click', (e) => {
                if (!box.contains(e.target)) {
                    closeMenu();
                }
            });
        });
    }

    function updateBulkSelectedCount() {
        const count = document.querySelectorAll('.js-card-checkbox:checked').length;
        const badge = document.getElementById('bulkSelectedCountBadge');
        if (badge) {
            badge.textContent = String(count);
        }
        const warning = document.getElementById('bulkDecisionWarning');
        if (warning && count > 0) {
            warning.classList.add('d-none');
            warning.classList.remove('d-flex');
        }
        if (count > 0) {
            hideCuratorInlineNotice();
        }
        return count;
    }

    function toggleAllReportCards(master) {
        document.querySelectorAll('.js-card-checkbox').forEach(cb => {
            cb.checked = master.checked;
        });
        updateBulkSelectedCount();
    }

    function openBulkDecisionModal() {
        updateBulkSelectedCount();
        const warning = document.getElementById('bulkDecisionWarning');
        if (warning) {
            warning.classList.add('d-none');
            warning.classList.remove('d-flex');
        }
        const modalEl = document.getElementById('bulkDecisionModal');
        if (modalEl) {
            const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
            modal.show();
        }
    }

    function submitBulkDecision(form) {
        const container = document.getElementById('bulkDecisionHiddenInputs');
        const warning = document.getElementById('bulkDecisionWarning');
        container.innerHTML = '';

        const checked = document.querySelectorAll('.js-card-checkbox:checked');
        if (checked.length === 0) {
            if (warning) {
                warning.classList.remove('d-none');
                warning.classList.add('d-flex');
            }
            return false;
        }

        checked.forEach(cb => {
            const inp = document.createElement('input');
            inp.type = 'hidden';
            inp.name = 'reportCardIds';
            inp.value = cb.value;
            container.appendChild(inp);
        });
        return true;
    }

    function submitPublishSelected(form) {
        const container = document.getElementById('bulkSelectedContainer');
        container.innerHTML = '';
        const checked = document.querySelectorAll('.js-card-checkbox:checked');
        if (checked.length === 0) {
            showCuratorInlineNotice('Спочатку позначте прапорцями потрібних учнів у таблиці табелів.');
            return false;
        }
        checked.forEach(cb => {
            const inp = document.createElement('input');
            inp.type = 'hidden';
            inp.name = 'reportCardIds';
            inp.value = cb.value;
            container.appendChild(inp);
        });
        return true;
    }

    function openEditCardModal(btn) {
        document.getElementById('editCardId').value = btn.dataset.id || '';
        document.getElementById('editCardStudentName').innerText = btn.dataset.student || '';
        document.getElementById('editMissedTotal').value = btn.dataset.total || '0';
        document.getElementById('editMissedIllness').value = btn.dataset.illness || '0';
        document.getElementById('editCouncilDecision').value = btn.dataset.decision || '';
        document.getElementById('editProtocolNumber').value = btn.dataset.protocol || '';
        document.getElementById('editProtocolDate').value = btn.dataset.date || '';

        const modal = bootstrap.Modal.getOrCreateInstance(document.getElementById('editCardModal'));
        modal.show();
    }

    function updateMatrixScrollState() {
        const wrapper = document.getElementById('gbMatrixWrapper');
        if (!wrapper) return;
        const maxScroll = wrapper.scrollWidth - wrapper.clientWidth;
        if (wrapper.scrollLeft > 4) {
            wrapper.classList.add('is-scrolled-left');
        } else {
            wrapper.classList.remove('is-scrolled-left');
        }
        if (maxScroll > 4 && wrapper.scrollLeft < maxScroll - 4) {
            wrapper.classList.add('is-scrolled-right');
        } else {
            wrapper.classList.remove('is-scrolled-right');
        }
    }

    function scrollMatrixBy(delta) {
        const wrapper = document.getElementById('gbMatrixWrapper');
        if (!wrapper) return;
        wrapper.scrollBy({ left: delta, behavior: 'smooth' });
    }

    function scrollToTodayColumn() {
        const wrapper = document.getElementById('gbMatrixWrapper');
        if (!wrapper) return;
        const todayHeader = wrapper.querySelector('thead th.gb-today-col');
        if (!todayHeader) return;
        const targetOffset = todayHeader.offsetLeft - 310;
        wrapper.scrollTo({ left: Math.max(0, targetOffset), behavior: 'smooth' });
    }

    function styleReadonlyGradebookCells() {
        document.querySelectorAll('.js-readonly-cell').forEach(cell => {
            const val = (cell.textContent || '').trim().toUpperCase();
            if (!val) return;

            if (val === 'Н' || val === 'ХВ' || val === 'ПП') {
                cell.classList.add('gb-val-absent');
                return;
            }
            if (val === 'Н/А' || val === 'ЗВ' || val === 'ЗАР') {
                cell.classList.add('gb-val-status');
                return;
            }
            if (val === 'В') {
                cell.classList.add('gb-val-high');
                return;
            }
            if (val === 'Д') {
                cell.classList.add('gb-val-good');
                return;
            }
            if (val === 'С') {
                cell.classList.add('gb-val-mid');
                return;
            }
            if (val === 'П') {
                cell.classList.add('gb-val-low');
                return;
            }

            const num = Number(val.replace(',', '.'));
            if (!isNaN(num) && num > 0) {
                const ratio = (num * 100) / MAX_GRADE;
                if (ratio >= 80) cell.classList.add('gb-val-high');
                else if (ratio >= 58) cell.classList.add('gb-val-good');
                else if (ratio >= 33) cell.classList.add('gb-val-mid');
                else cell.classList.add('gb-val-low');
            }
        });
    }

    const CuratorScheduleFilter = (() => {
        const state = {
            category: 'ALL',
            subgroupId: 'ALL',
            studentId: 'ALL',
            parity: 'ALL',
            substitutedOnly: false,
            search: ''
        };

        function storageKey() {
            const root = document.getElementById('curatorScheduleWorkspace');
            const groupId = root ? root.dataset.groupId : 'default';
            return 'curator_schedule_filter_' + groupId;
        }

        function saveState() {
            try {
                sessionStorage.setItem(storageKey(), JSON.stringify(state));
            } catch (e) {}
        }

        function loadState() {
            try {
                const raw = sessionStorage.getItem(storageKey());
                if (!raw) return;
                const parsed = JSON.parse(raw);
                if (parsed && typeof parsed === 'object') {
                    state.category = parsed.category || 'ALL';
                    state.subgroupId = parsed.subgroupId || 'ALL';
                    state.studentId = parsed.studentId || 'ALL';
                    state.parity = parsed.parity || 'ALL';
                    state.substitutedOnly = Boolean(parsed.substitutedOnly);
                    state.search = parsed.search || '';
                }
            } catch (e) {}
        }

        function syncControls() {
            document.querySelectorAll('#curatorCategoryFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.dataset.category === state.category);
            });

            document.querySelectorAll('#curatorParityFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.dataset.parity === state.parity);
            });

            const subgroupSelect = document.getElementById('curatorSubgroupSelect');
            if (subgroupSelect) {
                const showSubgroup = state.category === 'ALL' || state.category === 'SUBGROUP';
                subgroupSelect.classList.toggle('d-none', !showSubgroup);
                if (!showSubgroup) {
                    state.subgroupId = 'ALL';
                }
                subgroupSelect.value = state.subgroupId;
            }

            const studentSelect = document.getElementById('curatorStudentSelect');
            if (studentSelect) {
                const showStudent = state.category === 'ALL' || state.category === 'INDIVIDUAL';
                studentSelect.classList.toggle('d-none', !showStudent);
                if (!showStudent) {
                    state.studentId = 'ALL';
                }
                studentSelect.value = state.studentId;
            }

            const searchInput = document.getElementById('curatorScheduleSearchInput');
            if (searchInput && searchInput.value !== state.search) {
                searchInput.value = state.search;
            }

            const subBtn = document.getElementById('curatorSubstitutedToggleBtn');
            if (subBtn) {
                subBtn.classList.toggle('btn-warning', state.substitutedOnly);
                subBtn.classList.toggle('text-dark', state.substitutedOnly);
                subBtn.classList.toggle('btn-outline-warning', !state.substitutedOnly);
            }

            const isDirty = state.category !== 'ALL'
                || state.subgroupId !== 'ALL'
                || state.studentId !== 'ALL'
                || state.parity !== 'ALL'
                || state.substitutedOnly
                || (state.search && state.search.trim().length > 0);

            const resetBtn = document.getElementById('curatorResetScheduleFiltersBtn');
            if (resetBtn) {
                resetBtn.classList.toggle('d-none', !isDirty);
            }
        }

        function apply() {
            const root = document.getElementById('curatorScheduleWorkspace');
            if (!root) return;

            syncControls();
            saveState();

            const query = (state.search || '').trim().toLowerCase();
            let visibleCount = 0;

            document.querySelectorAll('.js-sch-slot-card').forEach(card => {
                const cat = card.dataset.category || 'WHOLE_CLASS';
                const sgId = card.dataset.subgroupId || '';
                const stId = card.dataset.studentId || '';
                const parity = card.dataset.parity || 'ALL';
                const isSub = card.dataset.substituted === 'true';
                const haystack = card.dataset.search || '';

                let matches = true;

                if (state.category !== 'ALL' && cat !== state.category) {
                    matches = false;
                }
                if (matches && state.subgroupId !== 'ALL' && sgId !== state.subgroupId) {
                    matches = false;
                }
                if (matches && state.studentId !== 'ALL' && stId !== state.studentId) {
                    matches = false;
                }
                if (matches && state.parity !== 'ALL' && parity !== 'ALL' && parity !== state.parity) {
                    matches = false;
                }
                if (matches && state.substitutedOnly && !isSub) {
                    matches = false;
                }
                if (matches && query.length > 0 && !haystack.includes(query)) {
                    matches = false;
                }

                card.classList.toggle('d-none', !matches);
                if (matches) {
                    visibleCount++;
                }
            });

            document.querySelectorAll('.js-sch-cell').forEach(cell => {
                const visibleCards = cell.querySelectorAll('.js-sch-slot-card:not(.d-none)').length;
                const placeholder = cell.querySelector('.js-sch-cell-placeholder');
                if (placeholder) {
                    placeholder.classList.toggle('d-none', visibleCards > 0);
                }
            });

            const counterEl = document.getElementById('curatorVisibleLessonsCount');
            if (counterEl) {
                counterEl.innerText = String(visibleCount);
            }

            const emptyBanner = document.getElementById('curatorFilterEmptyBanner');
            const matrixWrap = document.getElementById('curatorScheduleMatrixWrap');
            if (emptyBanner && matrixWrap) {
                const showEmpty = visibleCount === 0;
                emptyBanner.classList.toggle('d-none', !showEmpty);
                matrixWrap.classList.toggle('d-none', showEmpty);
            }
        }

        function setCategory(cat) {
            state.category = cat || 'ALL';
            if (state.category === 'SUBGROUP') {
                state.studentId = 'ALL';
            } else if (state.category === 'INDIVIDUAL') {
                state.subgroupId = 'ALL';
            } else if (state.category === 'WHOLE_CLASS') {
                state.subgroupId = 'ALL';
                state.studentId = 'ALL';
            }
            apply();
        }

        function setSubgroup(subgroupId) {
            state.subgroupId = subgroupId || 'ALL';
            if (state.subgroupId !== 'ALL') {
                state.category = 'SUBGROUP';
                state.studentId = 'ALL';
            }
            apply();
        }

        function setStudent(studentId) {
            state.studentId = studentId || 'ALL';
            if (state.studentId !== 'ALL') {
                state.category = 'INDIVIDUAL';
                state.subgroupId = 'ALL';
            }
            apply();
        }

        function setParity(parity) {
            state.parity = parity || 'ALL';
            apply();
        }

        function toggleSubstitutedOnly() {
            state.substitutedOnly = !state.substitutedOnly;
            apply();
        }

        function setSearch(val) {
            state.search = val || '';
            apply();
        }

        function reset() {
            state.category = 'ALL';
            state.subgroupId = 'ALL';
            state.studentId = 'ALL';
            state.parity = 'ALL';
            state.substitutedOnly = false;
            state.search = '';
            apply();
        }

        function init() {
            if (document.getElementById('curatorScheduleWorkspace')) {
                loadState();
                apply();
            }
        }

        return {
            setCategory,
            setSubgroup,
            setStudent,
            setParity,
            toggleSubstitutedOnly,
            setSearch,
            reset,
            init
        };
    })();

    window.hideCuratorInlineNotice = hideCuratorInlineNotice;
    window.updateCuratorScrollState = updateCuratorScrollState;
    window.scrollCuratorMatrixBy = scrollCuratorMatrixBy;
    window.updateBulkSelectedCount = updateBulkSelectedCount;
    window.toggleAllReportCards = toggleAllReportCards;
    window.openBulkDecisionModal = openBulkDecisionModal;
    window.submitBulkDecision = submitBulkDecision;
    window.submitPublishSelected = submitPublishSelected;
    window.openEditCardModal = openEditCardModal;
    window.updateMatrixScrollState = updateMatrixScrollState;
    window.scrollMatrixBy = scrollMatrixBy;
    window.scrollToTodayColumn = scrollToTodayColumn;
    window.CuratorScheduleFilter = CuratorScheduleFilter;

    document.addEventListener('DOMContentLoaded', () => {
        initCuratorSummarySorting();
        initCuratorCardsSorting();
        initCuratorAttendanceSorting();
        initDecisionComboboxes();
        styleCuratorGradeCells();
        styleReadonlyGradebookCells();
        updateCuratorScrollState();
        updateBulkSelectedCount();
        CuratorScheduleFilter.init();

        window.addEventListener('resize', updateCuratorScrollState);

        const gbWrapper = document.getElementById('gbMatrixWrapper');
        if (gbWrapper) {
            updateMatrixScrollState();
            window.addEventListener('resize', updateMatrixScrollState);
            const todayCol = gbWrapper.querySelector('thead th.gb-today-col');
            const todayBtn = document.getElementById('gbScrollTodayBtn');
            if (todayCol && todayBtn) {
                todayBtn.classList.remove('d-none');
                scrollToTodayColumn();
            }
        }
    });
})();