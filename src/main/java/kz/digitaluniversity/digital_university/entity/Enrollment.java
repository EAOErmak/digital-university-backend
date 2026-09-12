package kz.digitaluniversity.digital_university.entity;

import jakarta.persistence.*;

@Table(name = "enrollments")
@Entity
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "student_id", nullable = false)
    Student student;

    @ManyToOne
    @JoinColumn(name = "course_id", nullable = false)
    Course course;
}
