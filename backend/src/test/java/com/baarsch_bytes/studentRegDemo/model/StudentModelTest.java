package com.baarsch_bytes.studentRegDemo.model;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudentModelTest {

    @Test
    void newStudentHasNoCourses() {
        Student student = new Student();

        assertTrue(student.getCourses().isEmpty());
    }

    @Test
    void addingCourseInitializesNullCollection() {
        Student student = new Student();
        student.setCourses(null);
        Course course = new Course();

        assertTrue(student.getCourses().isEmpty());

        student.addCourse(course);

        assertEquals(Set.of(course), student.getCourses().orElseThrow());
    }

    @Test
    void addingCoursesPreservesExistingEntriesAndPreventsDuplicates() {
        Student student = new Student();
        Course first = new Course();
        Course second = new Course();

        student.addCourse(first);
        student.addCourse(second);
        student.addCourse(first);

        assertEquals(
            Set.of(first, second),
            student.getCourses().orElseThrow()
        );
    }
}