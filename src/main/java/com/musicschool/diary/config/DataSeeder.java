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
import com.musicschool.diary.entity.GroupType;
import com.musicschool.diary.entity.LessonRecord;
import com.musicschool.diary.entity.LessonSession;
import com.musicschool.diary.entity.ParentStudentLink;
import com.musicschool.diary.entity.StudyGroup;
import com.musicschool.diary.entity.Subject;
import com.musicschool.diary.entity.TeachingFormat;
import com.musicschool.diary.entity.User;
import com.musicschool.diary.repository.EnrollmentRepository;
import com.musicschool.diary.repository.LessonSessionRepository;
import com.musicschool.diary.repository.ParentStudentLinkRepository;
import com.musicschool.diary.repository.StudyGroupRepository;
import com.musicschool.diary.repository.SubjectRepository;
import com.musicschool.diary.repository.UserRepository;

@Component
@Profile("!test")
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudyGroupRepository studyGroupRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonSessionRepository lessonSessionRepository;
    private final ParentStudentLinkRepository parentLinkRepository;

    public DataSeeder(UserRepository userRepository,
                      SubjectRepository subjectRepository,
                      StudyGroupRepository studyGroupRepository,
                      EnrollmentRepository enrollmentRepository,
                      LessonSessionRepository lessonSessionRepository,
                      ParentStudentLinkRepository parentLinkRepository) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.studyGroupRepository = studyGroupRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonSessionRepository = lessonSessionRepository;
        this.parentLinkRepository = parentLinkRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 5) {
            System.out.println("[DataSeeder] База даних вже містить інформацію. Генерація пропущена.");
            return;
        }

        System.out.println("[DataSeeder] Починаємо генерацію гібридних навчальних даних...");
        Random random = new Random();
        String defaultPasswordHash = BCrypt.hashpw("12345", BCrypt.gensalt());

        List<String> subjectNames = Arrays.asList("Фортепіано", "Гітара", "Вокал", "Скрипка", "Баян", "Флейта", "Теорія музики", "Сольфеджіо");
        List<Subject> subjects = new ArrayList<>();
        for (int i = 0; i < subjectNames.size(); i++) {
            Subject subject = new Subject();
            subject.setName(subjectNames.get(i));
            if (i >= 6) {
                subject.setDefaultFormat(TeachingFormat.GROUP);
            } else {
                subject.setDefaultFormat(TeachingFormat.INDIVIDUAL);
            }
            subjects.add(subjectRepository.save(subject));
        }

        String[] maleNames = {"Олександр", "Максим", "Іван", "Артем", "Дмитро", "Михайло", "Андрій", "Денис", "Євген", "Богдан"};
        String[] femaleNames = {"Марія", "Анна", "Софія", "Вікторія", "Дарина", "Анастасія", "Поліна", "Вероніка", "Юлія", "Олена"};
        String[] surnames = {"Коваленко", "Бондаренко", "Ткаченко", "Кравченко", "Олійник", "Шевченко", "Мельник", "Бойко", "Лисенко", "Петренко"};

        List<User> teachers = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            User teacher = new User();
            boolean isMale = random.nextBoolean();
            String name = (isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)];
            teacher.setFullName(name);
            teacher.setUsername("teacher" + i);
            teacher.setPassword(defaultPasswordHash);
            teacher.setRole("TEACHER");
            teacher.setSpecialization(subjects.get(i - 1).getName());
            teacher.setPhoneNumber("+38050" + (1000000 + random.nextInt(9000000)));
            teacher.setIsActive(true);
            teachers.add(userRepository.save(teacher));
        }

        List<User> students = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            User student = new User();
            boolean isMale = random.nextBoolean();
            String name = (isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)];
            student.setFullName(name);
            student.setUsername("student" + i);
            student.setPassword(defaultPasswordHash);
            student.setRole("STUDENT");
            student.setPhoneNumber("+38066" + (1000000 + random.nextInt(9000000)));
            student.setIsActive(true);
            students.add(userRepository.save(student));
        }

        List<User> parents = new ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            User parent = new User();
            boolean isMale = random.nextBoolean();
            String name = (isMale ? maleNames[random.nextInt(maleNames.length)] : femaleNames[random.nextInt(femaleNames.length)]) + " " + surnames[random.nextInt(surnames.length)];
            parent.setFullName(name);
            parent.setUsername("parent" + i);
            parent.setPassword(defaultPasswordHash);
            parent.setRole("PARENT");
            parent.setPhoneNumber("+38067" + (1000000 + random.nextInt(9000000)));
            parent.setIsActive(true);
            parents.add(userRepository.save(parent));
        }

        int studentIndex = 0;
        for (User parent : parents) {
            int childrenCount = random.nextInt(2) + 1;
            for (int j = 0; j < childrenCount; j++) {
                if (studentIndex < students.size()) {
                    ParentStudentLink link = new ParentStudentLink();
                    link.setParent(parent);
                    link.setStudent(students.get(studentIndex));
                    parentLinkRepository.save(link);
                    studentIndex++;
                }
            }
        }

        StudyGroup class1A = new StudyGroup();
        class1A.setName("1-А клас");
        class1A.setGroupType(GroupType.CLASS);
        class1A.setAcademicYear("2026-2027");
        class1A.setCurator(teachers.get(6));
        class1A.setStudents(new HashSet<>(students.subList(0, 15)));
        studyGroupRepository.save(class1A);

        StudyGroup class2B = new StudyGroup();
        class2B.setName("2-Б клас");
        class2B.setGroupType(GroupType.CLASS);
        class2B.setAcademicYear("2026-2027");
        class2B.setCurator(teachers.get(7));
        class2B.setStudents(new HashSet<>(students.subList(15, 30)));
        studyGroupRepository.save(class2B);

        StudyGroup choirGroup = new StudyGroup();
        choirGroup.setName("Зведений хор");
        choirGroup.setGroupType(GroupType.SUBGROUP);
        choirGroup.setAcademicYear("2026-2027");
        choirGroup.setCurator(teachers.get(2));
        choirGroup.setStudents(new HashSet<>(students.subList(0, 12)));
        studyGroupRepository.save(choirGroup);

        Enrollment groupEnrollment = new Enrollment();
        groupEnrollment.setStudyGroup(class1A);
        groupEnrollment.setTeacher(teachers.get(7));
        groupEnrollment.setSubject(subjects.get(7));
        Enrollment savedGroupEnrollment = enrollmentRepository.save(groupEnrollment);

        String[] groupTopics = {"Інтервали в мажорі", "Ритмічний диктант", "Тризвуки головних ступенів", "Читання з листа в групі"};
        for (int g = 0; g < 4; g++) {
            LessonSession session = new LessonSession();
            session.setEnrollment(savedGroupEnrollment);
            session.setLessonDate(LocalDateTime.now().minusDays((4 - g) * 7L));
            session.setLessonType("THEORY");
            session.setTopic(groupTopics[g]);
            session.setHomework("Виконати вправу №" + (g + 1) + " у робочому зошиті");

            for (User st : class1A.getStudents()) {
                LessonRecord record = new LessonRecord();
                record.setStudent(st);
                boolean present = random.nextInt(100) > 10;
                record.setIsPresent(present);
                if (present && random.nextInt(100) > 25) {
                    record.setGrade(random.nextInt(5) + 8);
                }
                session.addRecord(record);
            }
            lessonSessionRepository.save(session);
        }

        String[] topics = {"Вступне заняття", "Гамма До-мажор", "Вивчення етюду", "Робота над штрихами", "Читання з листа", "Повторення матеріалу", "Підготовка до концерту", "Технічний залік"};
        String[] homeworks = {"Вивчити напам'ять", "Грати повільно", "Розібрати нову п'єсу", "Повторити гами", "Без домашнього завдання"};
        String[] types = {"PRACTICAL", "PRACTICAL", "PRACTICAL", "THEORY", "EXAM", "CONCERT"};

        for (User student : students) {
            int enrollmentsCount = random.nextInt(2) + 1;
            List<Integer> usedTeacherIds = new ArrayList<>();

            for (int i = 0; i < enrollmentsCount; i++) {
                User teacher = teachers.get(random.nextInt(6));
                if (usedTeacherIds.contains(teacher.getId())) {
                    continue;
                }
                usedTeacherIds.add(teacher.getId());

                Subject subject = subjects.stream()
                        .filter(s -> s.getName().equals(teacher.getSpecialization()))
                        .findFirst()
                        .orElse(subjects.get(0));

                if (enrollmentRepository.existsByTeacherIdAndSubjectIdAndStudentId(teacher.getId(), subject.getId(), student.getId())) {
                    continue;
                }

                Enrollment enrollment = new Enrollment();
                enrollment.setStudent(student);
                enrollment.setTeacher(teacher);
                enrollment.setSubject(subject);
                Enrollment savedEnrollment = enrollmentRepository.save(enrollment);

                int lessonsCount = random.nextInt(6) + 6;
                LocalDateTime baseDate = LocalDateTime.now().minusDays(lessonsCount * 7L);

                for (int l = 0; l < lessonsCount; l++) {
                    LessonSession session = new LessonSession();
                    session.setEnrollment(savedEnrollment);
                    session.setLessonDate(baseDate.plusDays(l * 7L).plusHours(random.nextInt(5)));
                    session.setTopic(topics[random.nextInt(topics.length)]);
                    session.setHomework(homeworks[random.nextInt(homeworks.length)]);
                    session.setLessonType(types[random.nextInt(types.length)]);

                    LessonRecord record = new LessonRecord();
                    record.setStudent(student);
                    boolean isPresent = random.nextInt(100) > 10;
                    record.setIsPresent(isPresent);

                    if (isPresent && random.nextInt(100) > 30) {
                        record.setGrade(random.nextInt(6) + 7);
                    }

                    session.addRecord(record);
                    lessonSessionRepository.save(session);
                }
            }
        }

        System.out.println("[DataSeeder] Генерацію успішно завершено!");
    }
}