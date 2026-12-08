package com.baarsch_bytes.end2end;

import org.junit.jupiter.api.*;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.logging.LogType;
import org.openqa.selenium.logging.LoggingPreferences;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.nio.file.*;
import java.time.Duration;
import java.util.UUID;
import java.util.logging.Level;

import static org.junit.jupiter.api.Assertions.*;

/** Browser -> Vite proxy -> real Spring API -> H2, with explicit waits, not sleeps. */
class RegistrationUiTest {
    private WebDriver driver;
    private WebDriverWait wait;
    private final String baseUrl = System.getProperty("ui.baseUrl",
            System.getenv().getOrDefault("UI_BASE_URL", "http://localhost:5173"));

    @BeforeEach
    void openBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage",
                "--window-size=1440,1000");
        String binary = System.getenv("CHROME_BINARY");
        if (binary != null && !binary.isBlank()) options.setBinary(binary);
        LoggingPreferences logging = new LoggingPreferences();
        logging.enable(LogType.BROWSER, Level.ALL);
        options.setCapability("goog:loggingPrefs", logging);
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(20));
        wait.ignoring(StaleElementReferenceException.class);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(45));
        driver.get(baseUrl);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("course-list-table")));
    }

    @AfterEach
    void saveEvidenceAndClose(TestInfo info) throws Exception {
        if (driver == null) return;
        try {
            Path directory = Path.of("target", "screenshots");
            Files.createDirectories(directory);
            String name = info.getTestMethod().orElseThrow().getName();
            Files.copy(((TakesScreenshot) driver).getScreenshotAs(OutputType.FILE).toPath(),
                    directory.resolve(name + ".png"), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(directory.resolve(name + ".html"), driver.getPageSource());
            Files.writeString(directory.resolve(name + ".log"),
                    driver.manage().logs().get(LogType.BROWSER).getAll().toString());
        } finally {
            driver.quit();
        }
    }

    @Test @Tag("smoke")
    void navigationShowsBothApplicationScreens() {
        click("nav-student-list-link");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("student-list-table")));
        assertEquals("Students", driver.findElement(By.tagName("h1")).getText());
        click("nav-course-list-link");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("course-list-table")));
        assertEquals("Available Courses", driver.findElement(By.tagName("h1")).getText());
    }

    @Test @Tag("smoke")
    void studentCrudPersistsAcrossPageRefresh() {
        String name = unique("UI-Student");
        addStudent(name);
        By row = row("student-list-table", name);
        driver.findElement(row).findElement(By.cssSelector("button[id='edit-student-button']")).click();
        fill("edit-student-major", "Mathematics");
        fill("edit-student-gpa", "3.9");
        click("edit-student-save-button");
        wait.until(d -> d.findElement(row).getText().contains("Mathematics"));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.visibilityOfElementLocated(row));
        assertTrue(driver.findElement(row).getText().contains("Mathematics"));
        assertTrue(driver.findElement(row).getText().contains("3.9"));
        driver.findElement(row).findElement(By.cssSelector("button[id='delete-student-button']")).click();
        wait.until(ExpectedConditions.numberOfElementsToBe(row, 0));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("student-list-table")));
        assertTrue(driver.findElements(row).isEmpty(), "Deletion must persist on the backend");
    }

    @Test
    void courseEnrollmentRemovalUpdateAndDeletionPersist() {
        String student = unique("UI-Enrolled");
        String course = unique("UI-Course");
        addStudent(student);
        click("nav-course-list-link");
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("new-course-name")));
        fill("new-course-name", course);
        fill("new-course-instructor", "1");
        fill("new-course-max-size", "1");
        fill("new-course-room", "101");
        driver.findElement(By.xpath("//button[normalize-space()='Add Course']")).click();
        By row = row("course-list-table", course);
        wait.until(ExpectedConditions.visibilityOfElementLocated(row));
        new Select(driver.findElement(row).findElement(By.cssSelector("select")))
                .selectByVisibleText(student);
        driver.findElement(row).findElement(By.cssSelector("button[id='add-student-button']")).click();
        wait.until(d -> d.findElement(row).findElements(By.tagName("td")).get(4).getText().equals("1")
                && d.findElement(row).findElements(By.tagName("td")).get(5).getText().contains(student));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.visibilityOfElementLocated(row));
        assertEquals("1", driver.findElement(row).findElements(By.tagName("td")).get(4).getText());
        assertTrue(driver.findElement(row).findElements(By.tagName("td")).get(5).getText().contains(student));
        driver.findElement(row).findElement(By.cssSelector("button[id='edit-course-button']")).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("remove-student-select")));
        new Select(driver.findElement(By.id("remove-student-select"))).selectByVisibleText(student);
        click("remove-student-button");
        wait.until(d -> d.findElement(row).findElements(By.tagName("td")).get(4).getText().equals("0"));
        fill("edit-course-room", "202");
        click("edit-course-save-button");
        wait.until(d -> d.findElement(row).findElements(By.tagName("td")).get(3).getText().equals("202"));
        driver.findElement(row).findElement(By.cssSelector("button[id='delete-course-button']")).click();
        wait.until(ExpectedConditions.numberOfElementsToBe(row, 0));
        driver.navigate().refresh();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("course-list-table")));
        assertTrue(driver.findElements(row).isEmpty(), "Course deletion must persist");
        click("nav-student-list-link");
        By studentRow = row("student-list-table", student);
        wait.until(ExpectedConditions.visibilityOfElementLocated(studentRow));
        driver.findElement(studentRow).findElement(By.cssSelector("button[id='delete-student-button']")).click();
        wait.until(ExpectedConditions.numberOfElementsToBe(studentRow, 0));
    }

    private void addStudent(String name) {
        click("nav-student-list-link");
        fill("new-student-name", name);
        fill("new-student-major", "CS");
        fill("new-student-gpa", "3.5");
        click("add-student-button");
        wait.until(ExpectedConditions.visibilityOfElementLocated(row("student-list-table", name)));
    }

    private void fill(String id, String value) {
        WebElement input = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id(id)));
        input.clear();
        input.sendKeys(value);
    }
    private void click(String id) {
        wait.until(ExpectedConditions.elementToBeClickable(By.id(id))).click();
    }
    private static By row(String table, String name) {
        return By.xpath("//table[@id='" + table + "']/tbody/tr[td[1][normalize-space()='" + name + "']]");
    }
    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
