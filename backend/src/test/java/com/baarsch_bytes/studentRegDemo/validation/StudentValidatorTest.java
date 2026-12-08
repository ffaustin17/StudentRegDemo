package com.baarsch_bytes.studentRegDemo.validation;

import com.baarsch_bytes.studentRegDemo.model.Student;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import org.junit.jupiter.params.provider.MethodSource;

public class StudentValidatorTest {

    private final StudentValidator validator = new StudentValidator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("studentCases")
    void testStudentValidation(String scenario, Student student, boolean isSupposedToBeValid){
        assertEquals(isSupposedToBeValid, validator.isValid(student), "Scenario: " + scenario);
    }

    static Stream<Arguments> studentCases() {
        return Stream.of(
            arguments("null student", null, false),
            arguments("null name",
                new Student(null, "CS", 3.0), false),
            arguments("empty name",
                new Student("", "CS", 3.0), false),
            arguments("name exceeds 255 characters",
                new Student("A".repeat(256), "CS", 3.0), false),
            arguments("GPA below zero",
                new Student("Alex", "CS", -0.01), false),
            arguments("GPA above four",
                new Student("Alex", "CS", 4.01), false),
            arguments("null major",
                new Student("Alex", null, 3.0), false),
            arguments("empty major",
                new Student("Alex", "", 3.0), false),
            arguments("major exceeds 255 characters",
                new Student("Alex", "M".repeat(256), 3.0), false),
            arguments("ordinary valid student",
                new Student("Alex", "CS", 3.0), true),
            arguments("minimum valid GPA",
                new Student("Alex", "CS", 0.0), true),
            arguments("maximum valid GPA",
                new Student("Alex", "CS", 4.0), true),
            arguments("maximum valid field lengths",
                new Student("A".repeat(255), "M".repeat(255), 3.0), true)
        );
    }
}
