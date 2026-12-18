(() => {
    const TeacherScheduleFilter = (() => {
        const state = {
            category: 'ALL',
            parity: 'ALL',
            substitutedOnly: false,
            search: ''
        };

        function storageKey() {
            const root = document.getElementById('teacherScheduleWorkspace');
            const teacherId = root ? (root.dataset.teacherId || 'default') : 'default';
            return 'teacher_schedule_filter_' + teacherId;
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
                    state.parity = parsed.parity || 'ALL';
                    state.substitutedOnly = Boolean(parsed.substitutedOnly);
                    state.search = parsed.search || '';
                }
            } catch (e) {}
        }

        function updateCategoryCounts() {
            const cards = document.querySelectorAll('.js-sch-slot-card');
            let allCount = 0;
            let classesCount = 0;
            let individualCount = 0;

            cards.forEach(card => {
                const cat = card.dataset.category || 'WHOLE_CLASS';
                allCount++;
                if (cat === 'WHOLE_CLASS' || cat === 'SUBGROUP') {
                    classesCount++;
                } else if (cat === 'INDIVIDUAL') {
                    individualCount++;
                }
            });

            const allEl = document.getElementById('teacherCatCountAll');
            const classesEl = document.getElementById('teacherCatCountClasses');
            const individualEl = document.getElementById('teacherCatCountIndividual');

            if (allEl) allEl.innerText = String(allCount);
            if (classesEl) classesEl.innerText = String(classesCount);
            if (individualEl) individualEl.innerText = String(individualCount);
        }

        function syncControls() {
            document.querySelectorAll('#teacherCategoryFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.dataset.category === state.category);
            });

            document.querySelectorAll('#teacherParityFilterGroup .btn-seg').forEach(btn => {
                btn.classList.toggle('active', btn.dataset.parity === state.parity);
            });

            const searchInput = document.getElementById('teacherScheduleSearchInput');
            if (searchInput && searchInput.value !== state.search) {
                searchInput.value = state.search;
            }

            const subBtn = document.getElementById('teacherSubstitutedToggleBtn');
            if (subBtn) {
                subBtn.classList.toggle('btn-warning', state.substitutedOnly);
                subBtn.classList.toggle('text-dark', state.substitutedOnly);
                subBtn.classList.toggle('btn-outline-warning', !state.substitutedOnly);
            }

            const isDirty = state.category !== 'ALL'
                || state.parity !== 'ALL'
                || state.substitutedOnly
                || (state.search && state.search.trim().length > 0);

            const resetBtn = document.getElementById('teacherResetScheduleFiltersBtn');
            if (resetBtn) {
                resetBtn.classList.toggle('d-none', !isDirty);
            }
        }

        function apply() {
            const root = document.getElementById('teacherScheduleWorkspace');
            if (!root) return;

            syncControls();
            saveState();

            const query = (state.search || '').trim().toLowerCase();
            let visibleCount = 0;

            document.querySelectorAll('.js-sch-slot-card').forEach(card => {
                const cat = card.dataset.category || 'WHOLE_CLASS';
                const parity = (card.dataset.parity || 'EVERY').toUpperCase();
                const isSub = card.dataset.substituted === 'true';
                const haystack = card.dataset.search || '';

                let matches = true;

                if (state.category === 'CLASSES') {
                    matches = (cat === 'WHOLE_CLASS' || cat === 'SUBGROUP');
                } else if (state.category === 'INDIVIDUAL') {
                    matches = (cat === 'INDIVIDUAL');
                }

                if (matches && state.parity !== 'ALL' && parity !== 'EVERY' && parity !== 'ALL' && parity !== state.parity) {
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

            const counterEl = document.getElementById('teacherVisibleLessonsCount');
            if (counterEl) {
                counterEl.innerText = String(visibleCount);
            }

            const emptyBanner = document.getElementById('teacherFilterEmptyBanner');
            const matrixWrap = document.getElementById('teacherScheduleMatrixWrap');
            if (emptyBanner && matrixWrap) {
                const showEmpty = visibleCount === 0;
                emptyBanner.classList.toggle('d-none', !showEmpty);
                matrixWrap.classList.toggle('d-none', showEmpty);
            }
        }

        function setCategory(cat) {
            state.category = cat || 'ALL';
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
            state.parity = 'ALL';
            state.substitutedOnly = false;
            state.search = '';
            apply();
        }

        function init() {
            if (!document.getElementById('teacherScheduleWorkspace')) return;
            updateCategoryCounts();
            loadState();
            apply();
        }

        return {
            setCategory,
            setParity,
            toggleSubstitutedOnly,
            setSearch,
            reset,
            init
        };
    })();

    function openWeekDatePicker() {
        const picker = document.getElementById('teacherScheduleDatePicker');
        if (!picker) return;
        if (typeof picker.showPicker === 'function') {
            picker.showPicker();
        } else {
            picker.focus();
            picker.click();
        }
    }

    window.TeacherScheduleFilter = TeacherScheduleFilter;
    window.openWeekDatePicker = openWeekDatePicker;

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', TeacherScheduleFilter.init);
    } else {
        TeacherScheduleFilter.init();
    }
})();