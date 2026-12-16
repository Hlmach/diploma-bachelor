package com.musicschool.diary.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.dto.EffectiveLessonTypeDto;
import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.EnrollmentLessonType;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.repository.EnrollmentLessonTypeRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;

@Service
public class LessonTypeResolverService {

    private static final Comparator<EffectiveLessonTypeDto> EFFECTIVE_ORDER =
            Comparator.comparing(EffectiveLessonTypeDto::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(EffectiveLessonTypeDto::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final SchoolLessonTypeRepository lessonTypeRepo;
    private final EnrollmentLessonTypeRepository enrollmentSettingRepo;
    private final LessonSessionRepository lessonSessionRepo;

    public LessonTypeResolverService(SchoolLessonTypeRepository lessonTypeRepo,
                                     EnrollmentLessonTypeRepository enrollmentSettingRepo,
                                     LessonSessionRepository lessonSessionRepo) {
        this.lessonTypeRepo = lessonTypeRepo;
        this.enrollmentSettingRepo = enrollmentSettingRepo;
        this.lessonSessionRepo = lessonSessionRepo;
    }

    /**
     * Повертає всі види занять закладу з урахуванням індивідуальних налаштувань конкретного журналу.
     * Включає і деактивовані в школі типи, щоб історичні колонки журналу та підрахунок середнього балу працювали коректно.
     */
    @Transactional(readOnly = true)
    public List<EffectiveLessonTypeDto> resolveAllForEnrollment(Enrollment enrollment) {
        if (enrollment == null || enrollment.getSchool() == null || enrollment.getSchool().getId() == null) {
            return Collections.emptyList();
        }

        Integer schoolId = enrollment.getSchool().getId();
        List<SchoolLessonType> schoolTypes = lessonTypeRepo.findBySchoolIdOrderBySortOrderAscIdAsc(schoolId);
        if (schoolTypes.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Integer, EnrollmentLessonType> settingsByTypeId = new HashMap<>();
        if (enrollment.getId() != null) {
            for (EnrollmentLessonType setting : enrollmentSettingRepo.findByEnrollmentIdWithSchoolType(enrollment.getId())) {
                if (setting.getSchoolLessonType() != null && setting.getSchoolLessonType().getId() != null) {
                    settingsByTypeId.put(setting.getSchoolLessonType().getId(), setting);
                }
            }
        }

        Map<String, Long> sessionCountsByCode = countSessionsByLessonTypeCode(enrollment.getId());

        List<EffectiveLessonTypeDto> result = new ArrayList<>(schoolTypes.size());
        for (SchoolLessonType lt : schoolTypes) {
            EnrollmentLessonType setting = settingsByTypeId.get(lt.getId());
            boolean activeInSchool = Boolean.TRUE.equals(lt.getIsActive());
            boolean summary = Boolean.TRUE.equals(lt.getIsSummary());
            boolean defaultInSchool = summary || Boolean.TRUE.equals(lt.getIsDefault());

            boolean enabled;
            if (summary) {
                enabled = true;
            } else if (!activeInSchool) {
                enabled = false;
            } else if (setting != null && setting.getIsActive() != null) {
                enabled = setting.getIsActive();
            } else {
                enabled = defaultInSchool;
            }

            Double customWeight = (setting != null && setting.getCustomWeight() != null && setting.getCustomWeight() > 0)
                    ? setting.getCustomWeight()
                    : null;

            Integer effectiveSortOrder = (setting != null && setting.getSortOrder() != null && setting.getSortOrder() > 0)
                    ? setting.getSortOrder()
                    : lt.getSortOrder();

            long sessionCount = (lt.getCode() != null)
                    ? sessionCountsByCode.getOrDefault(lt.getCode().toUpperCase(Locale.ROOT), 0L)
                    : 0L;

            result.add(new EffectiveLessonTypeDto(
                    lt.getId(),
                    lt.getCode(),
                    lt.getName(),
                    lt.getShortName(),
                    lt.getBadgeColor(),
                    lt.getIconClass(),
                    lt.getWeight(),
                    customWeight,
                    summary,
                    defaultInSchool,
                    activeInSchool,
                    effectiveSortOrder,
                    enabled,
                    setting != null,
                    sessionCount
            ));
        }

        result.sort(EFFECTIVE_ORDER);
        return result;
    }

    /**
     * Повертає активні види занять закладу, доступні для налаштування вчителем у своєму журналі.
     */
    @Transactional(readOnly = true)
    public List<EffectiveLessonTypeDto> getConfigurableForEnrollment(Enrollment enrollment) {
        return resolveAllForEnrollment(enrollment).stream()
                .filter(EffectiveLessonTypeDto::getIsActive)
                .toList();
    }

    /**
     * Повертає тільки увімкнені для цього журналу види занять (для випадаючих списків при створенні уроків та КТП).
     */
    @Transactional(readOnly = true)
    public List<EffectiveLessonTypeDto> getEnabledForEnrollment(Enrollment enrollment) {
        List<EffectiveLessonTypeDto> all = resolveAllForEnrollment(enrollment);
        List<EffectiveLessonTypeDto> enabled = all.stream()
                .filter(EffectiveLessonTypeDto::isEnabled)
                .toList();

        boolean hasRegular = enabled.stream().anyMatch(lt -> !lt.isSummary());
        if (!hasRegular) {
            return all.stream()
                    .filter(EffectiveLessonTypeDto::getIsActive)
                    .toList();
        }
        return enabled;
    }

    /**
     * Повна мапа ефективних видів занять за кодом (для рендерингу колонок журналу та розрахунку вагового середнього).
     */
    @Transactional(readOnly = true)
    public Map<String, EffectiveLessonTypeDto> getEffectiveMapByCode(Enrollment enrollment) {
        Map<String, EffectiveLessonTypeDto> map = new LinkedHashMap<>();
        for (EffectiveLessonTypeDto dto : resolveAllForEnrollment(enrollment)) {
            if (dto.getCode() != null) {
                map.put(dto.getCode(), dto);
            }
        }
        return map;
    }

    /**
     * Базовий резолвінг для контексту школи без прив'язки до конкретного журналу.
     */
    @Transactional(readOnly = true)
    public Map<String, EffectiveLessonTypeDto> getSchoolMapByCode(School school) {
        if (school == null || school.getId() == null) {
            return Collections.emptyMap();
        }
        List<SchoolLessonType> schoolTypes = lessonTypeRepo.findBySchoolIdOrderBySortOrderAscIdAsc(school.getId());
        Map<String, EffectiveLessonTypeDto> map = new LinkedHashMap<>();
        for (SchoolLessonType lt : schoolTypes) {
            if (lt.getCode() == null) {
                continue;
            }
            boolean summary = Boolean.TRUE.equals(lt.getIsSummary());
            boolean defaultInSchool = summary || Boolean.TRUE.equals(lt.getIsDefault());
            boolean active = Boolean.TRUE.equals(lt.getIsActive());
            map.put(lt.getCode(), new EffectiveLessonTypeDto(
                    lt.getId(),
                    lt.getCode(),
                    lt.getName(),
                    lt.getShortName(),
                    lt.getBadgeColor(),
                    lt.getIconClass(),
                    lt.getWeight(),
                    null,
                    summary,
                    defaultInSchool,
                    active,
                    lt.getSortOrder(),
                    summary || (active && defaultInSchool),
                    false,
                    0L
            ));
        }
        return map;
    }

    public double resolveWeight(Map<String, EffectiveLessonTypeDto> effectiveMap, String lessonTypeCode) {
        if (effectiveMap == null || lessonTypeCode == null) {
            return 1.0;
        }
        EffectiveLessonTypeDto dto = effectiveMap.get(lessonTypeCode);
        if (dto == null || dto.getWeight() == null || dto.getWeight() <= 0) {
            return 1.0;
        }
        return dto.getWeight();
    }

    public boolean isSummary(Map<String, EffectiveLessonTypeDto> effectiveMap, String lessonTypeCode) {
        if (effectiveMap == null || lessonTypeCode == null) {
            return false;
        }
        EffectiveLessonTypeDto dto = effectiveMap.get(lessonTypeCode);
        return dto != null && dto.isSummary();
    }

    @Transactional(readOnly = true)
    public boolean isSummary(Enrollment enrollment, String lessonTypeCode) {
        if (enrollment == null || lessonTypeCode == null || lessonTypeCode.isBlank()) {
            return false;
        }
        return isSummary(getEffectiveMapByCode(enrollment), lessonTypeCode);
    }

    /**
     * Зберігає індивідуальні налаштування видів занять для журналу вчителя.
     * Якщо вид повністю збігається з налаштуваннями закладу за замовчуванням — зайвий запис перевизначення видаляється.
     */
    @Transactional
    public void saveEnrollmentSettings(Enrollment enrollment,
                                       List<Integer> enabledLessonTypeIds,
                                       Map<Integer, Double> customWeightsByLessonTypeId) {
        if (enrollment == null || enrollment.getId() == null || enrollment.getSchool() == null) {
            throw new IllegalArgumentException("Журнал не знайдено.");
        }

        List<SchoolLessonType> activeSchoolTypes =
                lessonTypeRepo.findBySchoolIdAndIsActiveTrueOrderBySortOrderAscIdAsc(enrollment.getSchool().getId());

        Set<Integer> enabledSet = (enabledLessonTypeIds != null)
                ? new HashSet<>(enabledLessonTypeIds)
                : Collections.emptySet();

        long regularEnabledCount = activeSchoolTypes.stream()
                .filter(lt -> !Boolean.TRUE.equals(lt.getIsSummary()))
                .filter(lt -> enabledSet.contains(lt.getId()))
                .count();

        if (regularEnabledCount == 0) {
            throw new IllegalArgumentException("У журналі має залишатися активним хоча б один поточний вид заняття.");
        }

        Map<Integer, EnrollmentLessonType> existingByTypeId = new HashMap<>();
        for (EnrollmentLessonType setting : enrollmentSettingRepo.findByEnrollmentIdWithSchoolType(enrollment.getId())) {
            if (setting.getSchoolLessonType() != null && setting.getSchoolLessonType().getId() != null) {
                existingByTypeId.put(setting.getSchoolLessonType().getId(), setting);
            }
        }

        for (SchoolLessonType lt : activeSchoolTypes) {
            boolean isSummary = Boolean.TRUE.equals(lt.getIsSummary());
            boolean schoolDefault = isSummary || Boolean.TRUE.equals(lt.getIsDefault());
            boolean desiredEnabled = isSummary || enabledSet.contains(lt.getId());

            Double rawCustomWeight = (customWeightsByLessonTypeId != null)
                    ? customWeightsByLessonTypeId.get(lt.getId())
                    : null;

            double schoolWeight = (lt.getWeight() != null && lt.getWeight() > 0) ? lt.getWeight() : 1.0;
            Double normalizedCustomWeight = normalizeCustomWeight(rawCustomWeight, schoolWeight);

            EnrollmentLessonType existing = existingByTypeId.get(lt.getId());

            if (desiredEnabled == schoolDefault && normalizedCustomWeight == null) {
                if (existing != null) {
                    enrollmentSettingRepo.delete(existing);
                }
                continue;
            }

            EnrollmentLessonType target = (existing != null) ? existing : new EnrollmentLessonType();
            target.setEnrollment(enrollment);
            target.setSchoolLessonType(lt);
            target.setIsActive(desiredEnabled);
            target.setCustomWeight(normalizedCustomWeight);
            if (target.getSortOrder() == null || target.getSortOrder() == 0) {
                target.setSortOrder(lt.getSortOrder() != null ? lt.getSortOrder() : 0);
            }
            if (target.getCountsTowardThematic() == null) {
                target.setCountsTowardThematic(true);
            }
            enrollmentSettingRepo.save(target);
        }
    }

    /**
     * Скидає індивідуальні налаштування журналу до параметрів закладу за замовчуванням.
     */
    @Transactional
    public void resetEnrollmentSettings(Enrollment enrollment) {
        if (enrollment != null && enrollment.getId() != null) {
            enrollmentSettingRepo.deleteByEnrollmentId(enrollment.getId());
        }
    }

    private Double normalizeCustomWeight(Double rawWeight, double schoolWeight) {
        if (rawWeight == null || rawWeight <= 0) {
            return null;
        }
        double clamped = Math.max(0.1, Math.min(10.0, Math.round(rawWeight * 10.0) / 10.0));
        if (Math.abs(clamped - schoolWeight) < 0.0001) {
            return null;
        }
        return clamped;
    }

    private Map<String, Long> countSessionsByLessonTypeCode(Integer enrollmentId) {
        if (enrollmentId == null) {
            return Collections.emptyMap();
        }
        List<LessonSession> sessions = lessonSessionRepo.findByEnrollmentIdOrderByLessonDateDesc(enrollmentId);
        if (sessions.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Long> counts = new HashMap<>();
        for (LessonSession session : sessions) {
            if (session.getLessonType() != null && !session.getLessonType().isBlank()) {
                String key = session.getLessonType().trim().toUpperCase(Locale.ROOT);
                counts.merge(key, 1L, Long::sum);
            }
        }
        return counts;
    }
}