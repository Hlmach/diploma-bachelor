package com.musicschool.diary.config;

import com.musicschool.diary.entity.*;
import com.musicschool.diary.repository.*;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Profile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

@Component
@Profile("!test")
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final LessonRepository lessonRepository;
    private final ParentStudentLinkRepository parentLinkRepository;

    public DataSeeder(UserRepository userRepository, SubjectRepository subjectRepository,
                      EnrollmentRepository enrollmentRepository, LessonRepository lessonRepository,
                      ParentStudentLinkRepository parentLinkRepository) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.lessonRepository = lessonRepository;
        this.parentLinkRepository = parentLinkRepository;
    }

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (userRepository.count() > 5) {
            System.out.println("[DataSeeder] База даних вже містить інформацію. Генерація пропущена.");
            return;
        }

        System.out.println("[DataSeeder] Починаємо генерацію даних із захешованими паролями...");
        Random random = new Random();

        String defaultPasswordHash = BCrypt.hashpw("12345", BCrypt.gensalt());

        List<String> subjectNames = Arrays.asList("Фортепіано", "Гітара", "Вокал", "Скрипка", "Баян", "Флейта", "Теорія музики", "Сольфеджіо");
        List<Subject> subjects = new ArrayList<>();
        for (String name : subjectNames) {
            Subject subject = new Subject();
            subject.setName(name);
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

        String[] topics = {"Вступне заняття", "Гамма До-мажор", "Вивчення етюду", "Робота над штрихами", "Читання з листа", "Повторення матеріалу", "Підготовка до концерту", "Технічний залік"};
        String[] homeworks = {"Вивчити напам'ять", "Грати повільно", "Розібрати нову п'єсу", "Повторити гами", "Без домашнього завдання"};
        String[] types = {"PRACTICAL", "PRACTICAL", "PRACTICAL", "THEORY", "EXAM", "CONCERT"};

        for (User student : students) {
            int enrollmentsCount = random.nextInt(3) + 1;
            
            for (int i = 0; i < enrollmentsCount; i++) {
                Enrollment enrollment = new Enrollment();
                enrollment.setStudent(student);
                User teacher = teachers.get(random.nextInt(teachers.size()));
                enrollment.setTeacher(teacher);
                
                Subject subject = subjects.stream().filter(s -> s.getName().equals(teacher.getSpecialization())).findFirst().orElse(subjects.get(0));
                enrollment.setSubject(subject);
                
                Enrollment savedEnrollment = enrollmentRepository.save(enrollment);

                int lessonsCount = random.nextInt(8) + 8;
                LocalDateTime lessonDate = LocalDateTime.now().minusDays(lessonsCount * 7L);

                for (int l = 0; l < lessonsCount; l++) {
                    Lesson lesson = new Lesson();
                    lesson.setEnrollment(savedEnrollment);
                    lesson.setLessonDate(lessonDate.plusDays(l * 7L).plusHours(random.nextInt(5)));
                    lesson.setTopic(topics[random.nextInt(topics.length)]);
                    lesson.setHomework(homeworks[random.nextInt(homeworks.length)]);
                    lesson.setLessonType(types[random.nextInt(types.length)]);
                    
                    boolean isPresent = random.nextInt(100) > 10;
                    lesson.setIsPresent(isPresent);

                    if (isPresent) {
                        if (random.nextInt(100) > 30) {
                            lesson.setGrade(random.nextInt(6) + 7);
                        }
                    } else {
                        lesson.setGrade(null);
                    }
                    
                    lessonRepository.save(lesson);
                }
            }
        }

        System.out.println("[DataSeeder] Генерацію успішно завершено!");
        System.out.println("Згенеровано:");
        System.out.println("- Учнів: 50 (Логіни: student1 ... student50, Пароль: 12345)");
        System.out.println("- Вчителів: 8 (Логіни: teacher1 ... teacher8, Пароль: 12345)");
        System.out.println("- Батьків: 30 (Логіни: parent1 ... parent30, Пароль: 12345)");
    }
}