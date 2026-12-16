(function () {
    'use strict';

    function updateActiveCounter() {
        const switches = document.querySelectorAll('.lt-enabled-switch');
        let activeCount = 0;
        switches.forEach(function (sw) {
            if (sw.checked) {
                activeCount++;
            }
        });
        const counter = document.getElementById('activeTypesCounter');
        if (counter) {
            counter.textContent = String(activeCount);
        }
    }

    window.fillSchoolDefaultWeights = function () {
        document.querySelectorAll('.lt-weight-input').forEach(function (inp) {
            const schoolW = inp.dataset.schoolWeight;
            if (schoolW) {
                inp.value = schoolW;
                inp.classList.remove('is-overridden');
            }
        });
    };

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('.lt-enabled-switch').forEach(function (sw) {
            sw.addEventListener('change', function () {
                const row = this.closest('tr');
                if (!row) return;
                const weightInput = row.querySelector('.lt-weight-input');
                if (this.checked) {
                    row.classList.remove('lt-row-disabled');
                    if (weightInput) {
                        weightInput.disabled = false;
                    }
                } else {
                    row.classList.add('lt-row-disabled');
                    if (weightInput) {
                        weightInput.disabled = true;
                    }
                }
                updateActiveCounter();
            });
        });

        document.querySelectorAll('.lt-weight-input').forEach(function (inp) {
            inp.addEventListener('input', function () {
                const schoolW = parseFloat(this.dataset.schoolWeight || '1');
                const curW = parseFloat((this.value || '').replace(',', '.'));
                if (!Number.isNaN(curW) && Math.abs(curW - schoolW) >= 0.01) {
                    this.classList.add('is-overridden');
                } else {
                    this.classList.remove('is-overridden');
                }
            });
        });

        const settingsForm = document.getElementById('lessonTypesSettingsForm');
        if (settingsForm) {
            settingsForm.addEventListener('submit', function () {
                document.querySelectorAll('.lt-weight-input:disabled').forEach(function (inp) {
                    inp.disabled = false;
                });
            });
        }

        const resetForm = document.getElementById('resetLessonTypesForm');
        if (resetForm) {
            resetForm.addEventListener('submit', function (event) {
                const message = resetForm.dataset.confirm ||
                    'Скинути всі індивідуальні налаштування видів занять та коефіцієнтів цього журналу до стандартів закладу?';
                if (!window.confirm(message)) {
                    event.preventDefault();
                }
            });
        }
    });
})();