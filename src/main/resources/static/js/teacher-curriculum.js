(function () {
    'use strict';

    let deleteTopicModalInstance = null;
    let topicModalInstance = null;

    function getDeleteTopicModal() {
        if (!deleteTopicModalInstance) {
            const el = document.getElementById('deleteTopicModal');
            if (el && window.bootstrap) {
                deleteTopicModalInstance = new bootstrap.Modal(el);
            }
        }
        return deleteTopicModalInstance;
    }

    function getTopicModal() {
        if (!topicModalInstance) {
            const el = document.getElementById('topicModal');
            if (el && window.bootstrap) {
                topicModalInstance = new bootstrap.Modal(el);
            }
        }
        return topicModalInstance;
    }

    function getNextLessonOrder() {
        const workspace = document.getElementById('curriculumWorkspace');
        if (!workspace || !workspace.dataset.nextOrder) {
            return 1;
        }
        const parsed = parseInt(workspace.dataset.nextOrder, 10);
        return Number.isNaN(parsed) ? 1 : parsed;
    }

    window.openDeleteTopicModal = function (btn) {
        const modal = getDeleteTopicModal();
        if (!modal || !btn) return;

        document.getElementById('deleteTopicId').value = btn.dataset.id || '';
        document.getElementById('delTopicNumLabel').innerText = btn.dataset.lessonOrder || '';

        const topic = (btn.dataset.topic || '').trim();
        const titleWrap = document.getElementById('delTopicTitleWrap');
        const titleLabel = document.getElementById('delTopicTitleLabel');
        if (topic) {
            titleLabel.innerText = topic;
            titleWrap.classList.remove('d-none');
        } else {
            titleWrap.classList.add('d-none');
        }
        modal.show();
    };

    window.openAddTopicModal = function () {
        const modal = getTopicModal();
        if (!modal) return;

        document.getElementById('topicModalTitle').innerHTML =
            '<i class="fas fa-plus-circle me-2 text-primary"></i>Додати тему до КТП';
        document.getElementById('topicId').value = '';
        document.getElementById('topicLessonOrder').value = getNextLessonOrder();
        document.getElementById('topicHours').value = 1;
        document.getElementById('topicPlannedDate').value = '';

        const typeSelect = document.getElementById('topicLessonType');
        if (typeSelect && typeSelect.options.length > 0) {
            typeSelect.selectedIndex = 0;
        }

        document.getElementById('topicText').value = '';
        document.getElementById('topicHomework').value = '';
        document.getElementById('topicNotes').value = '';
        modal.show();
    };

    window.openEditTopicModal = function (btn) {
        const modal = getTopicModal();
        if (!modal || !btn) return;

        document.getElementById('topicModalTitle').innerHTML =
            '<i class="fas fa-pen me-2 text-primary"></i>Редагувати тему КТП';
        document.getElementById('topicId').value = btn.dataset.id || '';
        document.getElementById('topicLessonOrder').value = btn.dataset.lessonOrder || 1;
        document.getElementById('topicHours').value = btn.dataset.hours || 1;
        document.getElementById('topicPlannedDate').value = btn.dataset.plannedDate || '';

        if (btn.dataset.lessonType) {
            document.getElementById('topicLessonType').value = btn.dataset.lessonType;
        }

        document.getElementById('topicText').value = btn.dataset.topic || '';
        document.getElementById('topicHomework').value = btn.dataset.homework || '';
        document.getElementById('topicNotes').value = btn.dataset.notes || '';
        modal.show();
    };
})();