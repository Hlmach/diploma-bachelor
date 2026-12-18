package com.musicschool.diary.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.AcademicYear;
import com.musicschool.diary.repository.AcademicYearRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Service
public class AcademicYearResetService {

    public static final String SCOPE_YEAR = "YEAR";
    public static final String SCOPE_ALL = "ALL";

    @PersistenceContext
    private EntityManager em;

    private final AcademicYearRepository academicYearRepository;

    public AcademicYearResetService(AcademicYearRepository academicYearRepository) {
        this.academicYearRepository = academicYearRepository;
    }

    public record ResetRequest(
            String scope,
            Integer yearId,
            boolean clearJournalsAndGrades,
            boolean clearCurriculum,
            boolean clearUnlinkedCurriculum,
            boolean clearReportCards,
            boolean clearSubstitutions,
            boolean clearScheduleSlots
    ) {
        public boolean hasAnySelection() {
            return clearJournalsAndGrades
                    || clearCurriculum
                    || clearUnlinkedCurriculum
                    || clearReportCards
                    || clearSubstitutions
                    || clearScheduleSlots;
        }
    }

    public record ResetPreview(
            String scope,
            Integer yearId,
            String yearName,
            LocalDate yearStart,
            LocalDate yearEnd,
            long sessionsCount,
            long sessionsOutsideYearCount,
            long recordsCount,
            long ktpCount,
            long unlinkedKtpCount,
            long reportCardsCount,
            long reportCardItemsCount,
            long substitutionsCount,
            long scheduleSlotsCount
    ) {
    }

    public record ResetResult(
            String scope,
            String yearName,
            long deletedSessions,
            long deletedRecords,
            long deletedKtp,
            long deletedReportCards,
            long deletedReportCardItems,
            long deletedSubstitutions,
            long deletedScheduleSlots
    ) {
    }

    @Transactional(readOnly = true)
    public ResetPreview preview(Integer schoolId, String rawScope, Integer yearId) {
        String scope = normalizeScope(rawScope);
        if (SCOPE_ALL.equals(scope)) {
            long sessions = countLong(
                    "SELECT COUNT(*) FROM lesson_sessions ls " +
                    "JOIN enrollments e ON e.id = ls.enrollment_id " +
                    "WHERE e.school_id = :schoolId",
                    schoolId, null, null, null
            );
            long records = countLong(
                    "SELECT COUNT(*) FROM lesson_records lr " +
                    "JOIN lesson_sessions ls ON ls.id = lr.session_id " +
                    "JOIN enrollments e ON e.id = ls.enrollment_id " +
                    "WHERE e.school_id = :schoolId",
                    schoolId, null, null, null
            );
            long ktp = countLong(
                    "SELECT COUNT(*) FROM curriculum_plan_items c " +
                    "JOIN enrollments e ON e.id = c.enrollment_id " +
                    "WHERE e.school_id = :schoolId",
                    schoolId, null, null, null
            );
            long reportCards = countLong(
                    "SELECT COUNT(*) FROM student_report_cards WHERE school_id = :schoolId",
                    schoolId, null, null, null
            );
            long reportCardItems = countLong(
                    "SELECT COUNT(*) FROM student_report_card_items rci " +
                    "JOIN student_report_cards rc ON rc.id = rci.report_card_id " +
                    "WHERE rc.school_id = :schoolId",
                    schoolId, null, null, null
            );
            long subs = countLong(
                    "SELECT COUNT(*) FROM teacher_substitutions WHERE school_id = :schoolId",
                    schoolId, null, null, null
            );
            long slots = countLong(
                    "SELECT COUNT(*) FROM schedule_slots WHERE school_id = :schoolId",
                    schoolId, null, null, null
            );

            return new ResetPreview(
                    SCOPE_ALL, null, "Усі навчальні роки", null, null,
                    sessions, 0L, records, ktp, 0L,
                    reportCards, reportCardItems, subs, slots
            );
        }

        AcademicYear year = requireYear(schoolId, yearId);
        LocalDateTime fromDt = year.getStartDate().atStartOfDay();
        LocalDateTime toExclusiveDt = year.getEndDate().plusDays(1).atStartOfDay();

        long sessions = countLong(
                "SELECT COUNT(*) FROM lesson_sessions ls " +
                "JOIN enrollments e ON e.id = ls.enrollment_id " +
                "WHERE e.school_id = :schoolId " +
                "AND ls.lesson_date >= :fromTs AND ls.lesson_date < :toTs",
                schoolId, null, fromDt, toExclusiveDt
        );
        long totalSessions = countLong(
                "SELECT COUNT(*) FROM lesson_sessions ls " +
                "JOIN enrollments e ON e.id = ls.enrollment_id " +
                "WHERE e.school_id = :schoolId",
                schoolId, null, null, null
        );
        long records = countLong(
                "SELECT COUNT(*) FROM lesson_records lr " +
                "JOIN lesson_sessions ls ON ls.id = lr.session_id " +
                "JOIN enrollments e ON e.id = ls.enrollment_id " +
                "WHERE e.school_id = :schoolId " +
                "AND ls.lesson_date >= :fromTs AND ls.lesson_date < :toTs",
                schoolId, null, fromDt, toExclusiveDt
        );
        long ktpLinked = countLong(
                "SELECT COUNT(*) FROM curriculum_plan_items c " +
                "JOIN enrollments e ON e.id = c.enrollment_id " +
                "WHERE e.school_id = :schoolId " +
                "AND c.academic_term_id IN (SELECT id FROM academic_terms WHERE academic_year_id = :yearId)",
                schoolId, year.getId(), null, null
        );
        long ktpUnlinked = countLong(
                "SELECT COUNT(*) FROM curriculum_plan_items c " +
                "JOIN enrollments e ON e.id = c.enrollment_id " +
                "WHERE e.school_id = :schoolId AND c.academic_term_id IS NULL",
                schoolId, null, null, null
        );
        long reportCards = countLong(
                "SELECT COUNT(*) FROM student_report_cards " +
                "WHERE school_id = :schoolId AND academic_year_id = :yearId",
                schoolId, year.getId(), null, null
        );
        long reportCardItems = countLong(
                "SELECT COUNT(*) FROM student_report_card_items rci " +
                "JOIN student_report_cards rc ON rc.id = rci.report_card_id " +
                "WHERE rc.school_id = :schoolId AND rc.academic_year_id = :yearId",
                schoolId, year.getId(), null, null
        );
        long subs = countSubstitutionsForYear(schoolId, year.getStartDate(), year.getEndDate());
        long slots = countLong(
                "SELECT COUNT(*) FROM schedule_slots WHERE school_id = :schoolId",
                schoolId, null, null, null
        );

        return new ResetPreview(
                SCOPE_YEAR, year.getId(), year.getName(), year.getStartDate(), year.getEndDate(),
                sessions, Math.max(0L, totalSessions - sessions), records,
                ktpLinked, ktpUnlinked, reportCards, reportCardItems, subs, slots
        );
    }

    @Transactional
    public ResetResult execute(Integer schoolId, ResetRequest req) {
        String scope = normalizeScope(req.scope());
        ResetPreview counts = preview(schoolId, scope, req.yearId());

        em.flush();

        long deletedSessions = 0L;
        long deletedRecords = 0L;
        long deletedKtp = 0L;
        long deletedReportCards = 0L;
        long deletedReportCardItems = 0L;
        long deletedSubstitutions = 0L;
        long deletedScheduleSlots = 0L;

        if (SCOPE_ALL.equals(scope)) {
            if (req.clearJournalsAndGrades()) {
                deletedRecords = counts.recordsCount();
                deletedSessions = executeUpdate(
                        "DELETE FROM lesson_sessions ls " +
                        "USING enrollments e " +
                        "WHERE ls.enrollment_id = e.id AND e.school_id = :schoolId",
                        schoolId, null, null, null
                );
            }
            if (req.clearCurriculum()) {
                deletedKtp = executeUpdate(
                        "DELETE FROM curriculum_plan_items c " +
                        "USING enrollments e " +
                        "WHERE c.enrollment_id = e.id AND e.school_id = :schoolId",
                        schoolId, null, null, null
                );
            }
            if (req.clearReportCards()) {
                deletedReportCardItems = counts.reportCardItemsCount();
                deletedReportCards = executeUpdate(
                        "DELETE FROM student_report_cards WHERE school_id = :schoolId",
                        schoolId, null, null, null
                );
            }
            if (req.clearSubstitutions()) {
                deletedSubstitutions = executeUpdate(
                        "DELETE FROM teacher_substitutions WHERE school_id = :schoolId",
                        schoolId, null, null, null
                );
            }
        } else {
            AcademicYear year = requireYear(schoolId, req.yearId());
            LocalDateTime fromDt = year.getStartDate().atStartOfDay();
            LocalDateTime toExclusiveDt = year.getEndDate().plusDays(1).atStartOfDay();

            if (req.clearJournalsAndGrades()) {
                deletedRecords = counts.recordsCount();
                deletedSessions = executeUpdate(
                        "DELETE FROM lesson_sessions ls " +
                        "USING enrollments e " +
                        "WHERE ls.enrollment_id = e.id AND e.school_id = :schoolId " +
                        "AND ls.lesson_date >= :fromTs AND ls.lesson_date < :toTs",
                        schoolId, null, fromDt, toExclusiveDt
                );
            }
            if (req.clearCurriculum()) {
                deletedKtp += executeUpdate(
                        "DELETE FROM curriculum_plan_items c " +
                        "USING enrollments e " +
                        "WHERE c.enrollment_id = e.id AND e.school_id = :schoolId " +
                        "AND c.academic_term_id IN (SELECT id FROM academic_terms WHERE academic_year_id = :yearId)",
                        schoolId, year.getId(), null, null
                );
            }
            if (req.clearUnlinkedCurriculum()) {
                deletedKtp += executeUpdate(
                        "DELETE FROM curriculum_plan_items c " +
                        "USING enrollments e " +
                        "WHERE c.enrollment_id = e.id AND e.school_id = :schoolId " +
                        "AND c.academic_term_id IS NULL",
                        schoolId, null, null, null
                );
            }
            if (req.clearReportCards()) {
                deletedReportCardItems = counts.reportCardItemsCount();
                deletedReportCards = executeUpdate(
                        "DELETE FROM student_report_cards " +
                        "WHERE school_id = :schoolId AND academic_year_id = :yearId",
                        schoolId, year.getId(), null, null
                );
            }
            if (req.clearSubstitutions()) {
                Query q = em.createNativeQuery(
                        "DELETE FROM teacher_substitutions " +
                        "WHERE school_id = :schoolId " +
                        "AND start_date <= :yearEnd AND end_date >= :yearStart"
                );
                q.setParameter("schoolId", schoolId);
                q.setParameter("yearStart", Date.valueOf(year.getStartDate()));
                q.setParameter("yearEnd", Date.valueOf(year.getEndDate()));
                deletedSubstitutions = q.executeUpdate();
            }
        }

        if (req.clearScheduleSlots()) {
            deletedScheduleSlots = executeUpdate(
                    "DELETE FROM schedule_slots WHERE school_id = :schoolId",
                    schoolId, null, null, null
            );
        }

        em.clear();

        return new ResetResult(
                scope,
                counts.yearName(),
                deletedSessions,
                deletedRecords,
                deletedKtp,
                deletedReportCards,
                deletedReportCardItems,
                deletedSubstitutions,
                deletedScheduleSlots
        );
    }

    private AcademicYear requireYear(Integer schoolId, Integer yearId) {
        if (yearId == null) {
            throw new IllegalArgumentException("Не обрано навчальний рік");
        }
        return academicYearRepository.findByIdAndSchoolId(yearId, schoolId)
                .orElseThrow(() -> new IllegalArgumentException("Навчальний рік не знайдено"));
    }

    private String normalizeScope(String rawScope) {
        if (SCOPE_ALL.equalsIgnoreCase(rawScope)) {
            return SCOPE_ALL;
        }
        if (SCOPE_YEAR.equalsIgnoreCase(rawScope)) {
            return SCOPE_YEAR;
        }
        throw new IllegalArgumentException("Некоректний режим очистки");
    }

    private long countSubstitutionsForYear(Integer schoolId, LocalDate yearStart, LocalDate yearEnd) {
        Query q = em.createNativeQuery(
                "SELECT COUNT(*) FROM teacher_substitutions " +
                "WHERE school_id = :schoolId " +
                "AND start_date <= :yearEnd AND end_date >= :yearStart"
        );
        q.setParameter("schoolId", schoolId);
        q.setParameter("yearStart", Date.valueOf(yearStart));
        q.setParameter("yearEnd", Date.valueOf(yearEnd));
        return ((Number) q.getSingleResult()).longValue();
    }

    private long countLong(String sql, Integer schoolId, Integer yearId, LocalDateTime fromDt, LocalDateTime toDt) {
        Query q = em.createNativeQuery(sql);
        bindParams(q, schoolId, yearId, fromDt, toDt);
        return ((Number) q.getSingleResult()).longValue();
    }

    private long executeUpdate(String sql, Integer schoolId, Integer yearId, LocalDateTime fromDt, LocalDateTime toDt) {
        Query q = em.createNativeQuery(sql);
        bindParams(q, schoolId, yearId, fromDt, toDt);
        return q.executeUpdate();
    }

    private void bindParams(Query q, Integer schoolId, Integer yearId, LocalDateTime fromDt, LocalDateTime toDt) {
        q.setParameter("schoolId", schoolId);
        if (yearId != null) {
            q.setParameter("yearId", yearId);
        }
        if (fromDt != null && toDt != null) {
            q.setParameter("fromTs", Timestamp.valueOf(fromDt));
            q.setParameter("toTs", Timestamp.valueOf(toDt));
        }
    }
}