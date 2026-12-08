package com.baarsch_bytes.api;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/** Real HTTP contract tests: no mocked controllers, repositories, or database. */
class RegistrationApiTest {
    private final RequestSpecification api = new RequestSpecBuilder()
            .setBaseUri(System.getProperty("api.baseUrl",
                    System.getenv().getOrDefault("API_BASE_URL", "http://localhost:8080")))
            .setContentType(ContentType.JSON).build();
    private final List<Long> studentIds = new ArrayList<>();
    private final List<Long> courseIds = new ArrayList<>();

    @AfterEach
    void removeOnlyThisTestsData() {
        // Delete owning course relationships before students. Never reset shared data.
        for (Long id : courseIds) given().spec(api).delete("/api/courses/{id}", id);
        for (Long id : studentIds) given().spec(api).delete("/api/students/{id}", id);
    }

    @Test
    void studentCanBeCreatedReadUpdatedAndDeleted() {
        String name = unique("API-Student");
        long id = createStudent(name);
        given().spec(api).get("/api/students/{id}", id).then()
                .statusCode(200).contentType(ContentType.JSON)
                .body("name", equalTo(name)).body("major", equalTo("CS"));
        given().spec(api).body(studentJson(name, "Math", "3.9"))
                .put("/api/students/{id}", id).then().statusCode(200);
        given().spec(api).get("/api/students/{id}", id).then()
                .statusCode(200).body("major", equalTo("Math"))
                .body("gpa", equalTo(3.9f));
        given().spec(api).delete("/api/students/{id}", id).then().statusCode(200);
        given().spec(api).get("/api/students").then().statusCode(200)
                .body("name", not(hasItem(name)));
    }

    @ParameterizedTest(name = "GPA {0} is rejected")
    @ValueSource(doubles = {-0.01, 4.01})
    void invalidGpaIsRejectedWithoutPersistingStudent(double gpa) {
        String name = unique("Invalid-GPA");
        given().spec(api).body(studentJson(name, "CS", Double.toString(gpa)))
                .post("/api/students").then().statusCode(400).body("gpa", notNullValue());
        given().spec(api).get("/api/students").then().statusCode(200)
                .body("name", not(hasItem(name)));
    }

    @ParameterizedTest(name = "Missing or invalid fields: {0}")
    @ValueSource(strings = {
            "{\"name\":\"\",\"major\":\"CS\",\"gpa\":3.0}",
            "{\"name\":\"Alex\",\"major\":\"\",\"gpa\":3.0}",
            "{\"name\":\"Alex\",\"major\":\"CS\"}"
    })
    void missingStudentFieldsAreRejected(String json) {
        given().spec(api).body(json).post("/api/students").then().statusCode(400);
    }

    @ParameterizedTest(name = "Capacity {0} is rejected")
    @ValueSource(ints = {0, -1})
    void nonpositiveCourseCapacityIsRejected(int capacity) {
        given().spec(api).body(courseJson(unique("Invalid-Course"), capacity))
                .post("/api/courses").then().statusCode(400).body("maxSize", notNullValue());
    }

    @Test
    void courseCrudEnrollmentCapacityAndRemovalWorkTogether() {
        String courseName = unique("API-Course");
        String firstName = unique("Enrolled");
        long first = createStudent(firstName);
        long second = createStudent(unique("Waiting"));
        long course = createCourse(courseName);

        given().spec(api).body(Long.toString(first)).put("/api/courses/addStudent/{id}", course)
                .then().statusCode(200);
        given().spec(api).get("/api/courses/getEnrollment/{id}", course)
                .then().statusCode(200).body(equalTo("1"));
        given().spec(api).get("/api/courses").then().statusCode(200)
                .body("find { it.id == " + course + " }.roster", hasItem(firstName));
        given().spec(api).body(Long.toString(second)).put("/api/courses/addStudent/{id}", course)
                .then().statusCode(400).body(equalTo("Course is full"));
        given().spec(api).body(Long.toString(first)).put("/api/courses/removeStudent/{id}", course)
                .then().statusCode(200);
        given().spec(api).get("/api/courses/getEnrollment/{id}", course)
                .then().statusCode(200).body(equalTo("0"));
        given().spec(api).body(Long.toString(first)).put("/api/courses/removeStudent/{id}", course)
                .then().statusCode(400).body(equalTo("Student not in that course"));
        given().spec(api).body(courseJson(courseName, 2)).put("/api/courses/{id}", course)
                .then().statusCode(200);
        given().spec(api).get("/api/courses").then().statusCode(200)
                .body("find { it.id == " + course + " }.maxSize", equalTo(2));
        given().spec(api).delete("/api/courses/{id}", course).then().statusCode(200);
        given().spec(api).get("/api/courses").then().statusCode(200)
                .body("name", not(hasItem(courseName)));
    }

    @Test
    void missingResourcesReturnExpectedErrors() {
        given().spec(api).delete("/api/students/{id}", Long.MAX_VALUE).then().statusCode(404);
        given().spec(api).get("/api/courses/getEnrollment/{id}", Long.MAX_VALUE)
                .then().statusCode(400).body(equalTo("-1"));
        given().spec(api).body("1").put("/api/courses/addStudent/{id}", Long.MAX_VALUE)
                .then().statusCode(400);
    }

    private long createStudent(String name) {
        given().spec(api).body(studentJson(name, "CS", "3.5")).post("/api/students")
                .then().statusCode(200).body("message", containsString(name));
        long id = given().spec(api).get("/api/students").then().statusCode(200)
                .extract().jsonPath().getLong("find { it.name == '" + name + "' }.id");
        studentIds.add(id);
        return id;
    }

    private long createCourse(String name) {
        given().spec(api).body(courseJson(name, 1)).post("/api/courses")
                .then().statusCode(200);
        long id = given().spec(api).get("/api/courses").then().statusCode(200)
                .extract().jsonPath().getLong("find { it.name == '" + name + "' }.id");
        courseIds.add(id);
        return id;
    }

    private static String unique(String prefix) { return prefix + "-" + UUID.randomUUID(); }
    private static String studentJson(String name, String major, String gpa) {
        return "{\"name\":\"%s\",\"major\":\"%s\",\"gpa\":%s}".formatted(name, major, gpa);
    }
    private static String courseJson(String name, int capacity) {
        return "{\"name\":\"%s\",\"instructor\":1,\"maxSize\":%d,\"room\":\"101\"}".formatted(name, capacity);
    }
}
