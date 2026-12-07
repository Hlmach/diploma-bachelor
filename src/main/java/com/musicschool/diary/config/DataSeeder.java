package com.musicschool.diary.config;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.mindrot.jbcrypt.BCrypt;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.musicschool.diary.entity.Enrollment;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.School;
import com.musicschool.diary.entity.SchoolType;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.TeachingFormat;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.SchoolRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;
import com.musicschool.diary.service.SchoolSettingsService;

@Component
@Profile("!test")
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonSessionRepository lessonSessionRepository;
    private final ParentStudentLinkRepository parentLinkRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolSettingsService settingsService;

    public DataSeeder(UserRepository userRepository,
                      SubjectRepository subjectRepository,
                      StudyGroupRepository studyGroupRepository,
                      EnrollmentRepository enrollmentRepository,
                      LessonSessionRepository lessonSessionRepository,
                      ParentStudentLinkRepository parentLinkRepository,
                      SchoolRepository schoolRepository,
                      SchoolSettingsService settingsService) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonSessionRepository = lessonSessionRepository;
        this.parentLinkRepository = parentLinkRepository;
        this.schoolRepository = schoolRepository;
        this.settingsService = settingsService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 5) {
            System.out.println("[DataSeeder] База даних вже містить інформацію. Генерація пропущена.");
            return;
        }

        System.out.println("[DataSeeder] Починаємо генерацію даних для закладів освіти...");
        Random random = new Random();
        String defaultPasswordHash = BCrypt.hashpw("12345", BCrypt.gensalt());

        School generalSchool = schoolRepository.findById(1).orElseGet(() -> {
            School s = new School();
            s.setName("Спеціалізована школа № 115");
            s.setShortName("СШ № 115");
            s.setCity("Київ");
            s.setSchoolType(SchoolType.GENERAL);
            return schoolRepository.save(s);
        });
        settingsService.applyPreset(generalSchool, SchoolType.GENERAL, false);

        userRepository.findByUsername("admin").ifPresent(admin -> {
            if (admin.getSchool() == null) {
                admin.setSchool(generalSchool);
                userRepository.save(admin);
            }
        });

        if (settingsService.isMultiTenantMode() && userRepository.findByUsername("superadmin").isEmpty()) {
            User superAdmin = new User();
            superAdmin.setFullName("Адміністратор Платформи");
            superAdmin.setUsername("superadmin");
            superAdmin.setPassword(BCrypt.hashpw("super123", BCrypt.gensalt()));
            superAdmin.setRole("SUPER_ADMIN");
            superAdmin.setIsActive(true);
            userRepository.save(superAdmin);
        }

        String[] maleNames = {"Олександр", "Максим", "Іван", "Артем", "Дмитро", "Михайло", "Андрій", "Денис", "Євген", "Богдан"};
        String[] femaleNames = {"Марія", "Анна", "Софія", "Вікторія", "Дарина", "Анастасія", "Поліна", "Вероніка", "Юлія", "Олена"};
        String[] surnames = {"Коваленко", "Бондаренко", "Ткаченко", "Кравченко", "Олійник", "Шевченко", "Мельник", "Бойко", "Лисенко", "Петренко"};

        List<String> generalSubjectNames = Arrays.asList(
                "Алгебра", "Геометрія", "Українська мова", "Історія України",
                "Англійська мова", "Інформатика", "Фізика", "Біологія"
        );
        List<Subject> generalSubjects = new ArrayList<>();
        for (String sName : generalSubjectNames) {
            Subject subject = new Subject();
            subject.setSchool(generalSchool);
            subject.setName(sName);
            subject.setDefaultFormat(TeachingFormat.HYBRID);
            generalSubjects.add(subjectRepository.save(subject));
        }

        List<User> genTeachers = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            User teacher = new User();
            teacher.setSchool(generalSchool);
            boolean isMale = random.nextBoolean();
            teacher.setFullName((isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)]);
            teacher.setUsername("teacher" + i);
            teacher.setPassword(defaultPasswordHash);
            teacher.setRole("TEACHER");
            teacher.setSpecialization(generalSubjects.get(i - 1).getName());
            teacher.setPhoneNumber("+38050" + (1000000 + random.nextInt(9000000)));
            teacher.setIsActive(true);
            genTeachers.add(userRepository.save(teacher));
        }

        List<User> genStudents = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            User student = new User();
            student.setSchool(generalSchool);
            boolean isMale = random.nextBoolean();
            student.setFullName((isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)]);
            student.setUsername("student" + i);
            student.setPassword(defaultPasswordHash);
            student.setRole("STUDENT");
            student.setPhoneNumber("+38066" + (1000000 + random.nextInt(9000000)));
            student.setIsActive(true);
            genStudents.add(userRepository.save(student));
        }

        List<User> genParents = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            User parent = new User();
            parent.setSchool(generalSchool);
            boolean isMale = random.nextBoolean();
            parent.setFullName((isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)]);
            parent.setUsername("parent" + i);
            parent.setPassword(defaultPasswordHash);
            parent.setRole("PARENT");
            parent.setPhoneNumber("+38067" + (1000000 + random.nextInt(9000000)));
            parent.setIsActive(true);
            genParents.add(userRepository.save(parent));
        }

        int stIdx = 0;
        for (User parent : genParents) {
            for (int j = 0; j < 2 && stIdx < genStudents.size(); j++) {
                ParentStudentLink link = new ParentStudentLink();
                link.setParent(parent);
                link.setStudent(genStudents.get(stIdx++));
                parentLinkRepository.save(link);
            }
        }

        StudyGroup class8A = new StudyGroup();
        class8A.setSchool(generalSchool);
        class8A.setName("8-А клас");
        class8A.setGroupType("CLASS");
        class8A.setAcademicYear("2026-2027");
        class8A.setCurator(genTeachers.get(0));
        class8A.setStudents(new HashSet<>(genStudents.subList(0, 16)));
        studyGroupRepository.save(class8A);

        StudyGroup sub8A1 = new StudyGroup();
        sub8A1.setSchool(generalSchool);
        sub8A1.setName("8-А (Підгрупа 1)");
        sub8A1.setGroupType("SUBGROUP");
        sub8A1.setAcademicYear("2026-2027");
        sub8A1.setCurator(genTeachers.get(4));
        sub8A1.setStudents(new HashSet<>(genStudents.subList(0, 8)));
        studyGroupRepository.save(sub8A1);

        StudyGroup class9B = new StudyGroup();
        class9B.setSchool(generalSchool);
        class9B.setName("9-Б клас");
        class9B.setGroupType("CLASS");
        class9B.setAcademicYear("2026-2027");
        class9B.setCurator(genTeachers.get(2));
        class9B.setStudents(new HashSet<>(genStudents.subList(16, 30)));
        studyGroupRepository.save(class9B);

        StudyGroup stemClub = new StudyGroup();
        stemClub.setSchool(generalSchool);
        stemClub.setName("Факультатив з програмування");
        stemClub.setGroupType("ELECTIVE");
        stemClub.setAcademicYear("2026-2027");
        stemClub.setCurator(genTeachers.get(5));
        stemClub.setStudents(new HashSet<>(genStudents.subList(4, 14)));
        studyGroupRepository.save(stemClub);

        Enrollment algebra8A = new Enrollment();
        algebra8A.setSchool(generalSchool);
        algebra8A.setStudyGroup(class8A);
        algebra8A.setTeacher(genTeachers.get(0));
        algebra8A.setSubject(generalSubjects.get(0));
        algebra8A = enrollmentRepository.save(algebra8A);

        String[] genTopics = {"Квадратні корені", "Теорема Вієта", "Лабораторний практикум з функцій", "Тематична контрольна робота"};
        String[] genTypes = {"LESSON", "LESSON", "LAB", "TEST"};
        for (int g = 0; g < 4; g++) {
            LessonSession session = new LessonSession();
            session.setEnrollment(algebra8A);
            session.setLessonDate(LocalDateTime.now().minusDays((4 - g) * 5L));
            session.setLessonType(genTypes[g]);
            session.setTopic(genTopics[g]);
            session.setHomework("Опрацювати §" + (g + 10) + ", виконати №" + (120 + g * 5));

            for (User st : class8A.getStudents()) {
                LessonRecord record = new LessonRecord();
                record.setStudent(st);
                boolean present = random.nextInt(100) > 8;
                record.setIsPresent(present);
                if (present && (g == 3 || random.nextInt(100) > 35)) {
                    record.setGrade(random.nextInt(5) + 8);
                }
                session.addRecord(record);
            }
            lessonSessionRepository.save(session);
        }

        Enrollment indPlan = new Enrollment();
        indPlan.setSchool(generalSchool);
        indPlan.setStudent(genStudents.get(0));
        indPlan.setTeacher(genTeachers.get(2));
        indPlan.setSubject(generalSubjects.get(2));
        indPlan = enrollmentRepository.save(indPlan);

        LessonSession indSession = new LessonSession();
        indSession.setEnrollment(indPlan);
        indSession.setLessonDate(LocalDateTime.now().minusDays(2));
        indSession.setLessonType("LESSON");
        indSession.setTopic("Синтаксичний розбір речення (індивідуальне заняття)");
        indSession.setHomework("Вправа 48");
        LessonRecord indRec = new LessonRecord();
        indRec.setStudent(genStudents.get(0));
        indRec.setIsPresent(true);
        indRec.setGrade(11);
        indSession.addRecord(indRec);
        lessonSessionRepository.save(indSession);

        if (settingsService.isMultiTenantMode()) {
            School artSchool = new School();
            artSchool.setName("Київська дитяча школа мистецтв № 3");
            artSchool.setShortName("КДШМ № 3");
            artSchool.setCity("Київ");
            artSchool.setSchoolType(SchoolType.ARTS_AND_SPORTS);
            artSchool = schoolRepository.save(artSchool);
            settingsService.applyPreset(artSchool, SchoolType.ARTS_AND_SPORTS, true);

            User artAdmin = new User();
            artAdmin.setSchool(artSchool);
            artAdmin.setFullName("Директор Школи Мистецтв");
            artAdmin.setUsername("art_admin");
            artAdmin.setPassword(BCrypt.hashpw("admin123", BCrypt.gensalt()));
            artAdmin.setRole("ADMIN");
            artAdmin.setIsActive(true);
            userRepository.save(artAdmin);

            Subject piano = new Subject();
            piano.setSchool(artSchool);
            piano.setName("Фортепіано");
            piano.setDefaultFormat(TeachingFormat.INDIVIDUAL);
            piano = subjectRepository.save(piano);

            Subject solfeggio = new Subject();
            solfeggio.setSchool(artSchool);
            solfeggio.setName("Сольфеджіо");
            solfeggio.setDefaultFormat(TeachingFormat.GROUP);
            solfeggio = subjectRepository.save(solfeggio);

            User artTeacher = new User();
            artTeacher.setSchool(artSchool);
            artTeacher.setFullName("Олена Лисенко");
            artTeacher.setUsername("art_teacher1");
            artTeacher.setPassword(defaultPasswordHash);
            artTeacher.setRole("TEACHER");
            artTeacher.setSpecialization("Фортепіано та сольфеджіо");
            artTeacher.setIsActive(true);
            artTeacher = userRepository.save(artTeacher);

            List<User> artStudents = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                User st = new User();
                st.setSchool(artSchool);
                st.setFullName(femaleNames[i % femaleNames.length] + " " + surnames[(i + 2) % surnames.length]);
                st.setUsername("art_student" + i);
                st.setPassword(defaultPasswordHash);
                st.setRole("STUDENT");
                st.setIsActive(true);
                artStudents.add(userRepository.save(st));
            }

            StudyGroup ensemble = new StudyGroup();
            ensemble.setSchool(artSchool);
            ensemble.setName("Камерний ансамбль «Натхнення»");
            ensemble.setGroupType("ENSEMBLE");
            ensemble.setAcademicYear("2026-2027");
            ensemble.setCurator(artTeacher);
            ensemble.setStudents(new HashSet<>(artStudents));
            studyGroupRepository.save(ensemble);

            Enrollment pianoInd = new Enrollment();
            pianoInd.setSchool(artSchool);
            pianoInd.setStudent(artStudents.get(0));
            pianoInd.setTeacher(artTeacher);
            pianoInd.setSubject(piano);
            pianoInd = enrollmentRepository.save(pianoInd);

            LessonSession artSession = new LessonSession();
            artSession.setEnrollment(pianoInd);
            artSession.setLessonDate(LocalDateTime.now().minusDays(3));
            artSession.setLessonType("PRACTICAL");
            artSession.setTopic("Робота над кантиленою у п'єсі П. Чайковського");
            artSession.setHomework("Відпрацювати фразування у 1-й частині");
            LessonRecord artRec = new LessonRecord();
            artRec.setStudent(artStudents.get(0));
            artRec.setIsPresent(true);
            artRec.setGrade(12);
            artSession.addRecord(artRec);
            lessonSessionRepository.save(artSession);
        }

        System.out.println("[DataSeeder] Генерацію успішно завершено!");
    }
}