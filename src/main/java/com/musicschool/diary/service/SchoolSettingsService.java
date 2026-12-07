package com.musicschool.diary.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolGroupType;
import com.musicschool.diary.entity.SchoolLessonType;
import com.musicschool.diary.entity.SchoolType;
import com.musicschool.diary.repository.SchoolGroupTypeRepository;
import com.musicschool.diary.repository.SchoolLessonTypeRepository;
import com.musicschool.diary.repository.SchoolRepository;

@Service
public class SchoolSettingsService {

    private final SchoolRepository schoolRepo;
    private final SchoolLessonTypeRepository lessonTypeRepo;
    private final SchoolGroupTypeRepository groupTypeRepo;

    @Value("${app.deployment-mode:MULTI_TENANT}")
    private String deploymentMode;

    public SchoolSettingsService(SchoolRepository schoolRepo,
                                 SchoolLessonTypeRepository lessonTypeRepo,
                                 SchoolGroupTypeRepository groupTypeRepo) {
        this.schoolRepo = schoolRepo;
        this.lessonTypeRepo = lessonTypeRepo;
        this.groupTypeRepo = groupTypeRepo;
    }

    public boolean isMultiTenantMode() {
        return !"SINGLE_SCHOOL".equalsIgnoreCase(deploymentMode);
    }

    public School getPrimarySchool() {
        return schoolRepo.findFirstByOrderByIdAsc().orElse(null);
    }

    public String generateUniqueCode(String rawName, Predicate<String> existsCheck) {
        String base = transliterateToCode(rawName);
        if (base.isEmpty()) {
            base = "ITEM";
        }
        if (base.length() > 45) {
            base = base.substring(0, 45).replaceAll("_+$", "");
        }

        String candidate = base;
        int counter = 2;
        while (existsCheck.test(candidate)) {
            candidate = base + "_" + counter;
            counter++;
        }
        return candidate;
    }

    public String transliterateToCode(String input) {
        if (input == null) {
            return "";
        }
        String lower = input.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            switch (c) {
                case 'а' -> sb.append("a");
                case 'б' -> sb.append("b");
                case 'в' -> sb.append("v");
                case 'г' -> sb.append("h");
                case 'ґ' -> sb.append("g");
                case 'д' -> sb.append("d");
                case 'е' -> sb.append("e");
                case 'є' -> sb.append("ye");
                case 'ж' -> sb.append("zh");
                case 'з' -> sb.append("z");
                case 'и' -> sb.append("y");
                case 'і' -> sb.append("i");
                case 'ї' -> sb.append("yi");
                case 'й' -> sb.append("y");
                case 'к' -> sb.append("k");
                case 'л' -> sb.append("l");
                case 'м' -> sb.append("m");
                case 'н' -> sb.append("n");
                case 'о' -> sb.append("o");
                case 'п' -> sb.append("p");
                case 'р' -> sb.append("r");
                case 'с' -> sb.append("s");
                case 'т' -> sb.append("t");
                case 'у' -> sb.append("u");
                case 'ф' -> sb.append("f");
                case 'х' -> sb.append("kh");
                case 'ц' -> sb.append("ts");
                case 'ч' -> sb.append("ch");
                case 'ш' -> sb.append("sh");
                case 'щ' -> sb.append("shch");
                case 'ю' -> sb.append("yu");
                case 'я' -> sb.append("ya");
                case 'ь', '\'', '’' -> { }
                default -> {
                    if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                        sb.append(c);
                    } else {
                        sb.append('_');
                    }
                }
            }
        }
        return sb.toString()
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "")
                .toUpperCase(Locale.ROOT);
    }

    @Transactional
    public void applyPreset(School school, SchoolType targetType, boolean replaceExisting) {
        school.setSchoolType(targetType);

        List<SchoolLessonType> lessonTypes = new ArrayList<>();
        List<SchoolGroupType> groupTypes = new ArrayList<>();

        switch (targetType) {
            case ARTS_AND_SPORTS -> {
                school.setCuratorLabel("Куратор / Тренер-викладач");
                school.setGroupLabel("Група / Секція / Ансамбль");
                school.setLessonLabel("Заняття / Тренування");
                school.setDefaultTeachingFormat("INDIVIDUAL");

                lessonTypes.add(new SchoolLessonType(school, "PRACTICAL", "Спеціальність / Тренування", "Практ.", "primary", "fa-palette", 1.0, false, 1));
                lessonTypes.add(new SchoolLessonType(school, "THEORY", "Теоретичне заняття", "Теорія", "info", "fa-book", 1.0, false, 2));
                lessonTypes.add(new SchoolLessonType(school, "SHOWCASE", "Академконцерт / Змагання", "Виступ", "warning", "fa-trophy", 1.5, true, 3));
                lessonTypes.add(new SchoolLessonType(school, "EXAM", "Іспит / Контрольний норматив", "Іспит", "danger", "fa-medal", 2.0, true, 4));
                lessonTypes.add(new SchoolLessonType(school, "SEMESTER", "Семестрова оцінка", "Семестр.", "success", "fa-award", 2.0, true, 5));

                groupTypes.add(new SchoolGroupType(school, "CLASS", "Навчальна група / Клас", "primary", "fa-users", 1));
                groupTypes.add(new SchoolGroupType(school, "ENSEMBLE", "Ансамбль / Хор / Команда", "info", "fa-trophy", 2));
                groupTypes.add(new SchoolGroupType(school, "SECTION", "Творча майстерня / Секція", "warning", "fa-star", 3));
            }
            case MILITARY -> {
                school.setCuratorLabel("Офіцер-вихователь / Класний керівник");
                school.setGroupLabel("Взвод (клас) / Відділення");
                school.setLessonLabel("Урок / Заняття");
                school.setDefaultTeachingFormat("GROUP");

                lessonTypes.add(new SchoolLessonType(school, "LESSON", "Загальноосвітній урок", "Урок", "primary", "fa-book-open", 1.0, false, 1));
                lessonTypes.add(new SchoolLessonType(school, "DRILL_PRACTICE", "Практичне / Польове заняття", "Практ.", "info", "fa-compass", 1.2, false, 2));
                lessonTypes.add(new SchoolLessonType(school, "NORM", "Фізичний / Вогневий норматив", "Норматив", "warning", "fa-stopwatch", 1.5, false, 3));
                lessonTypes.add(new SchoolLessonType(school, "TEST", "Контрольна робота / Залік", "Залік", "danger", "fa-file-shield", 1.5, false, 4));
                lessonTypes.add(new SchoolLessonType(school, "THEMATIC", "Тематична оцінка", "Темат.", "secondary", "fa-layer-group", 2.0, true, 5));
                lessonTypes.add(new SchoolLessonType(school, "SEMESTER", "Семестрова оцінка", "Семестр.", "success", "fa-award", 2.0, true, 6));

                groupTypes.add(new SchoolGroupType(school, "PLATOON", "Взвод (навчальний клас)", "primary", "fa-shield-halved", 1));
                groupTypes.add(new SchoolGroupType(school, "SQUAD", "Відділення / Підгрупа", "info", "fa-users", 2));
                groupTypes.add(new SchoolGroupType(school, "ELECTIVE", "Спецкурс / Секція", "warning", "fa-star", 3));
            }
            case SCIENTIFIC -> {
                school.setCuratorLabel("Класний керівник / Науковий куратор");
                school.setGroupLabel("Клас / Наукове товариство");
                school.setLessonLabel("Урок / Семінар");
                school.setDefaultTeachingFormat("GROUP");

                lessonTypes.add(new SchoolLessonType(school, "LESSON", "Профільний урок / Лекція", "Урок", "primary", "fa-book-open", 1.0, false, 1));
                lessonTypes.add(new SchoolLessonType(school, "LAB", "Лабораторний практикум", "Лаб.", "info", "fa-microscope", 1.2, false, 2));
                lessonTypes.add(new SchoolLessonType(school, "SEMINAR", "Науковий семінар / Колоквіум", "Семінар", "secondary", "fa-comments", 1.3, false, 3));
                lessonTypes.add(new SchoolLessonType(school, "RESEARCH", "Захист дослідження / МАН", "Дослідж.", "warning", "fa-flask-vial", 2.0, true, 4));
                lessonTypes.add(new SchoolLessonType(school, "TEST", "Контрольна / Олімпіадний тур", "Контр.", "danger", "fa-file-pen", 1.5, false, 5));
                lessonTypes.add(new SchoolLessonType(school, "SEMESTER", "Семестрова оцінка", "Семестр.", "success", "fa-award", 2.0, true, 6));

                groupTypes.add(new SchoolGroupType(school, "CLASS", "Профільний клас", "primary", "fa-atom", 1));
                groupTypes.add(new SchoolGroupType(school, "SUBGROUP", "Лабораторна підгрупа", "info", "fa-user-friends", 2));
                groupTypes.add(new SchoolGroupType(school, "LAB_GROUP", "Дослідницька секція / МАН", "warning", "fa-microscope", 3));
            }
            case CULTURAL -> {
                school.setCuratorLabel("Класний керівник / Наставник");
                school.setGroupLabel("Клас / Студія");
                school.setLessonLabel("Урок / Семінар");
                school.setDefaultTeachingFormat("GROUP");

                lessonTypes.add(new SchoolLessonType(school, "LESSON", "Поточний урок", "Урок", "primary", "fa-book-open", 1.0, false, 1));
                lessonTypes.add(new SchoolLessonType(school, "SEMINAR", "Семінар / Дискусійний клуб", "Семінар", "info", "fa-landmark", 1.2, false, 2));
                lessonTypes.add(new SchoolLessonType(school, "ESSAY", "Есе / Аналітична робота", "Есе", "warning", "fa-feather-pointed", 1.5, false, 3));
                lessonTypes.add(new SchoolLessonType(school, "PROJECT", "Культурологічний проєкт", "Проєкт", "secondary", "fa-masks-theater", 1.8, true, 4));
                lessonTypes.add(new SchoolLessonType(school, "TEST", "Контрольна робота", "Контр.", "danger", "fa-file-pen", 1.5, false, 5));
                lessonTypes.add(new SchoolLessonType(school, "SEMESTER", "Семестрова оцінка", "Семестр.", "success", "fa-award", 2.0, true, 6));

                groupTypes.add(new SchoolGroupType(school, "CLASS", "Навчальний клас", "primary", "fa-landmark", 1));
                groupTypes.add(new SchoolGroupType(school, "SUBGROUP", "Мовна / Профільна підгрупа", "info", "fa-language", 2));
                groupTypes.add(new SchoolGroupType(school, "STUDIO", "Культурологічна студія / Гурток", "warning", "fa-feather", 3));
            }
            default -> {
                school.setCuratorLabel("Класний керівник");
                school.setGroupLabel("Клас / Підгрупа");
                school.setLessonLabel("Урок");
                school.setDefaultTeachingFormat("GROUP");

                lessonTypes.add(new SchoolLessonType(school, "LESSON", "Поточний урок", "Урок", "primary", "fa-book-open", 1.0, false, 1));
                lessonTypes.add(new SchoolLessonType(school, "LAB", "Лабораторна / Практична", "Лаб./Пр.", "info", "fa-flask", 1.0, false, 2));
                lessonTypes.add(new SchoolLessonType(school, "TEST", "Контрольна / Самостійна", "Контр.", "danger", "fa-file-pen", 1.5, false, 3));
                lessonTypes.add(new SchoolLessonType(school, "THEMATIC", "Тематична оцінка", "Темат.", "warning", "fa-layer-group", 2.0, true, 4));
                lessonTypes.add(new SchoolLessonType(school, "SEMESTER", "Семестрова оцінка", "Семестр.", "success", "fa-award", 2.0, true, 5));

                groupTypes.add(new SchoolGroupType(school, "CLASS", "Навчальний клас", "primary", "fa-school", 1));
                groupTypes.add(new SchoolGroupType(school, "SUBGROUP", "Підгрупа", "info", "fa-user-friends", 2));
                groupTypes.add(new SchoolGroupType(school, "ELECTIVE", "Факультатив / Гурток", "warning", "fa-star", 3));
            }
        }

        schoolRepo.save(school);

        if (replaceExisting) {
            lessonTypeRepo.deleteBySchoolId(school.getId());
            groupTypeRepo.deleteBySchoolId(school.getId());
            lessonTypeRepo.flush();
            groupTypeRepo.flush();
        }

        for (SchoolLessonType lt : lessonTypes) {
            if (replaceExisting || lessonTypeRepo.findBySchoolIdAndCode(school.getId(), lt.getCode()).isEmpty()) {
                lessonTypeRepo.save(lt);
            }
        }
        for (SchoolGroupType gt : groupTypes) {
            if (replaceExisting || groupTypeRepo.findBySchoolIdAndCode(school.getId(), gt.getCode()).isEmpty()) {
                groupTypeRepo.save(gt);
            }
        }
    }
}