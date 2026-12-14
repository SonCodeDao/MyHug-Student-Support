package edu.myhug.selenium;

import static org.testng.Assert.assertTrue;

import java.time.Duration;
import java.util.UUID;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class SupportWorkflowIT {
  private final String baseUrl = System.getProperty("myhug.url", "http://localhost:8081")
      .replaceAll("/+$", "");
  private final String password = System.getenv().getOrDefault("MYHUG_SEL_PASSWORD", "123");
  private final long pause = Long.getLong("myhug.pause.ms", 2000L);
  private WebDriver browser;
  private WebDriverWait wait;

  @BeforeMethod
  public void openChrome() {
    browser = new ChromeDriver();
    wait = new WebDriverWait(browser, Duration.ofSeconds(15));
    browser.manage().window().maximize();
  }

  @AfterMethod(alwaysRun = true)
  public void closeChrome() {
    if (browser != null) {
      browser.quit();
    }
  }

  @Test
  public void lowRatingDoesNotReopenUntilStudentRequestsIt() throws InterruptedException {
    String id = createRequest();
    String staff = "/staff/cases/" + id;
    String student = "/student/cases/" + id;
    signIn("nam.demo", staff);
    transition("IN_PROGRESS");
    sendChat(staff, "Mình đã kiểm tra và gửi hướng dẫn làm thủ tục.");
    open(staff);
    transition("RESOLVED");
    status("resolved");

    signIn("an.demo", student);
    choose("rating", option -> "2".equals(option.getDomProperty("value")));
    click("form[action$='/feedback'] button[type='submit']");
    mainContains("2/5");
    status("resolved");

    click("details:has(form[action$='/follow-up']) summary");
    String reason = "Em cần kiểm tra lại thời hạn nộp hồ sơ.";
    fill("#follow-up-reason", reason);
    click("form[action$='/follow-up'] button[type='submit']");
    status("in_progress");

    signIn("nam.demo", staff + "/chat");
    mainContains(reason);
    Thread.sleep(pause);
  }

  @Test
  public void approvalWaitsForStaffToCheckNewInformation() throws InterruptedException {
    String id = createRequest();
    String staff = "/staff/cases/" + id;
    String student = "/student/cases/" + id;
    signIn("nam.demo", staff);
    transition("IN_PROGRESS");
    sendChat(staff, "Mình đã kiểm tra hồ sơ và gửi quản lý duyệt.");
    open(staff);
    transition("APPROVAL_PENDING");
    status("approval_pending");

    signIn("an.demo", student);
    sendChat(student, "Em vừa nhận được yêu cầu bổ sung giấy tờ từ đơn vị thực tập.");

    signIn("thu.demo", staff);
    click(".case-review-approve-form button[type='submit']");
    mainContains("Sinh viên vừa gửi thêm thông tin");
    status("approval_pending");
    fill("#review-return-note", "Kiểm tra lại giấy tờ sinh viên vừa đề cập.");
    click(".case-review-return-form button[type='submit']");
    status("in_progress");

    signIn("nam.demo", staff);
    sendChat(staff, "Mình đã kiểm tra thông tin bổ sung và cập nhật hướng dẫn.");
    open(staff);
    transition("APPROVAL_PENDING");

    signIn("thu.demo", staff);
    click(".case-review-approve-form button[type='submit']");
    status("resolved");
  }

  @Test
  public void applicationOwnershipChangesOnlyAfterInvitedStaffAccepts()
      throws InterruptedException {
    signIn("an.demo", "/student/procedures");
    click("form:has(input[name='procedureId'][value='xac-nhan']) button[type='submit']");
    wait.until(ExpectedConditions.urlMatches("/student/applications/\\d+$"));
    String student = browser.getCurrentUrl().substring(baseUrl.length());
    String staff = student.replace("/student/", "/staff/");
    fill("#purpose", "Kiểm thử bàn giao hồ sơ xin giấy xác nhận.");
    fill("#details", "Đề nghị cấp một bản xác nhận để nộp cho đơn vị thực tập.");
    fill("#field-destination", "Đơn vị thực tập MyHug Demo");
    fill("#field-copies", "1");
    click("#application-form button[value='submit']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.or(
        ExpectedConditions.invisibilityOfElementLocated(By.id("application-form")),
        ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".notice-error"))));
    assertTrue(browser.findElements(By.id("application-form")).isEmpty(),
        "Nộp hồ sơ thất bại: " + browser.findElements(By.cssSelector(".notice-error")).stream()
            .map(WebElement::getText).findFirst().orElse("Không có thông báo"));

    signIn("nam.demo", staff);
    click("button[name='action'][value='REVIEWING']");
    expectProcessor("Trần Hoàng Nam");
    inviteKhang();
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("application-handoff-pending")));
    expectProcessor("Trần Hoàng Nam");

    signIn("an.demo", student);
    expectProcessor("Trần Hoàng Nam");
    assertTrue(browser.findElements(By.id("application-handoff-pending")).isEmpty());

    signIn("khang.demo", staff);
    expectProcessor("Trần Hoàng Nam");
    assertTrue(browser.findElements(By.id("processing-note")).isEmpty(),
        "Người được mời chưa được sửa hồ sơ");
    click("form[action$='/handoff/accept'] button");
    expectProcessor("Võ Minh Khang");
    wait.until(ExpectedConditions.presenceOfElementLocated(By.id("processing-note")));
    assertTrue(!browser.findElement(By.id("processing-note")).isDisplayed());
    assertTrue(browser.findElements(By.id("application-handoff-pending")).isEmpty());

    signIn("an.demo", student);
    expectProcessor("Võ Minh Khang");

    loginAs("nam.demo");
    open(staff);
    wait.until(ExpectedConditions.urlContains("/access-denied"));

    signIn("khang.demo", staff);
    selectProcessingAction("APPROVAL_PENDING");
    fill("#processing-note", "Đã kiểm tra giấy tờ và đề nghị cấp xác nhận.");
    click("button[name='action'][value='APPROVAL_PENDING']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    signIn("thu.demo", staff);
    fill("#decision-note", "Đồng ý cấp giấy xác nhận cho sinh viên.");
    click("button[name='action'][value='APPROVED']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    signIn("an.demo", student);
    wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector("a[href$='/result']")));
    Thread.sleep(pause);
  }

  private void inviteKhang() throws InterruptedException {
    choose("assigneeId", option -> option.getDomProperty("textContent").contains("Võ Minh Khang"));
    click("form[action$='/assign'] button[type='submit']");
  }

  private void expectProcessor(String name) throws InterruptedException {
    By processor = By.id("application-processor");
    wait.until(ExpectedConditions.textToBePresentInElementLocated(processor, name));
    show(browser.findElement(processor));
  }

  @Test
  public void counterIntakeReferralSupplementAndPickup() throws Exception {
    String counter = "/staff/application-counter";
    signIn("nam.demo", counter + "?procedureId=xac-nhan-sinh-hoat");
    fill("#counter-new input[name='studentCode']", "SV20260001");
    fill("#counter-new textarea[name='purpose']", "Selenium: xác nhận tham gia hoạt động.");
    fill("#counter-new textarea[name='details']", "Đề nghị nhận một bản giấy xác nhận tại quầy.");
    click("#counter-new button[type='submit']");
    wait.until(ExpectedConditions.urlMatches("/staff/applications/\\d+$"));
    String staff = browser.getCurrentUrl().substring(baseUrl.length());
    String student = staff.replace("/staff/", "/student/");
    String id = staff.substring(staff.lastIndexOf('/') + 1);
    expectProcessor("Trần Hoàng Nam");

    click("details:has(button[data-processing-action='REFER']) summary");
    selectProcessingAction("REFER");
    fill("#processing-note", "Xin ý kiến về thời điểm trả giấy tại quầy.");
    click("button[name='action'][value='REFER']");
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("processing-note")));

    signIn("thu.demo", staff);
    assertTrue(browser.findElements(By.cssSelector("button[value='APPROVED']")).isEmpty());
    fill("#decision-note", "Có thể nhận tại quầy sau khi đủ minh chứng.");
    click("button[name='action'][value='RETURN']");
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("decision-note")));

    signIn("nam.demo", staff);
    selectProcessingAction("NEEDS_INFO");
    fill("#processing-note", "Bổ sung bản xác nhận tham gia hoạt động.");
    click("button[name='action'][value='NEEDS_INFO']");
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("processing-note")));

    signIn("khang.demo", counter);
    var file = java.nio.file.Files.createTempFile("myhug-selenium-", ".pdf");
    try {
      java.nio.file.Files.writeString(file, "%PDF-1.4\n%%EOF");
      lookupAtCounter("HS-" + id);
      browser.findElement(By.cssSelector("input[type='file']")).sendKeys(file.toAbsolutePath().toString());
      click("button[name='action'][value='SUPPLEMENT']");
      wait.until(ExpectedConditions.urlContains("/staff/application-counter"));
    } finally {
      java.nio.file.Files.deleteIfExists(file);
    }

    signIn("nam.demo", staff);
    selectProcessingAction("APPROVAL_PENDING");
    fill("#processing-note", "Đã kiểm tra minh chứng bổ sung tại quầy.");
    click("button[name='action'][value='APPROVAL_PENDING']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("processing-note")));

    signIn("thu.demo", staff);
    fill("#decision-note", "Đồng ý cấp giấy xác nhận tại quầy.");
    click("button[name='action'][value='APPROVED']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("decision-note")));

    signIn("khang.demo", counter);
    lookupAtCounter(id);
    click("button[name='action'][value='DELIVER']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.urlContains("/staff/application-counter"));

    signIn("an.demo", student);
    mainContains("Đã trả tại quầy");
    Thread.sleep(pause);
  }

  @Test
  public void routesSameApplicationReplacesReviewerAndCorrectsIssuedFile() throws Exception {
    signIn("an.demo", "/student/procedures");
    click("form:has(input[name='procedureId'][value='xac-nhan-thuc-tap']) button[type='submit']");
    wait.until(ExpectedConditions.urlMatches("/student/applications/\\d+$"));
    String student = browser.getCurrentUrl().substring(baseUrl.length());
    String staff = student.replace("/student/", "/staff/");
    String admin = student.replace("/student/", "/admin/");
    fill("#purpose", "Selenium: xin giấy giới thiệu thực tập.");
    fill("#details", "Đề nghị cấp một bản giấy giới thiệu thực tập.");
    click("#application-form button[value='submit']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("application-form")));

    signIn("nam.demo", staff);
    click("button[name='action'][value='REVIEWING']");
    expectProcessor("Trần Hoàng Nam");
    signIn("thu.demo", staff);
    click("details:has(#department-routing-form) summary");
    choose("routing-destination",
        option -> "Phòng hồ sơ sinh viên".equals(option.getDomProperty("value")));
    fill("#department-routing-form textarea", "Chuyển phòng chuyên trách để kiểm tra giấy giới thiệu.");
    click("#department-routing-form button[value='REQUEST']");
    expectProcessor("Trần Hoàng Nam");

    signIn("dung.demo", staff);
    click("#department-routing-form button[value='ACCEPT']");
    mainContains("Phòng hồ sơ sinh viên");
    signIn("mai.demo", staff);
    click("button[name='action'][value='REVIEWING']");
    expectProcessor("Lê Ngọc Mai");

    var directory = java.nio.file.Files.createTempDirectory("myhug-correction-");
    var original = directory.resolve("ban-dau.pdf");
    var replacement = directory.resolve("dinh-chinh.pdf");
    try {
      try (var document = new org.apache.pdfbox.pdmodel.PDDocument()) {
        document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
        document.save(original.toFile());
        document.getDocumentInformation().setTitle("Selenium correction");
        document.save(replacement.toFile());
      }
      browser.findElement(By.id("result-file")).sendKeys(original.toString());
      click(".result-upload-form button[type='submit'], .result-upload-form button:not([type])");
      mainContains("ban-dau.pdf");
      selectProcessingAction("APPROVAL_PENDING");
      fill("#processing-note", "Đã kiểm tra giấy tờ và tài liệu kết quả.");
      click("button[name='action'][value='APPROVAL_PENDING']");
      wait.until(ExpectedConditions.alertIsPresent()).accept();
      wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("processing-note")));

      signIn("dung.demo", staff);
      click("#reviewer-replacement summary");
      choose("replacement-reviewer",
          option -> "Lê Thu Phương".equals(option.getDomProperty("textContent").trim()));
      fill("#reviewer-replacement textarea", "Tôi có liên quan trực tiếp đến đơn vị nhận thực tập.");
      click("#reviewer-replacement button[type='submit']");
      open(staff);
      assertTrue(browser.findElements(By.id("decision-note")).isEmpty(),
          "Người đã rút khỏi hồ sơ vẫn có thể duyệt");
      signIn("phuong.demo", admin);
      fill("#decision-note", "Đồng ý cấp giấy giới thiệu thực tập.");
      click("button[name='action'][value='APPROVED']");
      wait.until(ExpectedConditions.alertIsPresent()).accept();
      wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("decision-note")));

      signIn("an.demo", student);
      WebElement oldFileLink = wait.until(ExpectedConditions.visibilityOfElementLocated(
          By.xpath("//div[contains(@class,'document-row')][.//strong[normalize-space()='ban-dau.pdf']]"
              + "//a[contains(@href,'/attachments/')]")));
      String oldFile = oldFileLink.getDomProperty("href");
      fill("#student-correction-form textarea", "Tên đơn vị thực tập trên giấy cần được đính chính.");
      click("#student-correction-form button[type='submit']");
      wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("student-correction-form")));

      signIn("phuong.demo", admin);
      fill("#review-correction-form textarea", "Đã sửa tên đơn vị thực tập theo hồ sơ.");
      choose("replace-result-file",
          option -> "ban-dau.pdf".equals(option.getDomProperty("textContent").trim()));
      browser.findElement(By.cssSelector("#review-correction-form input[type='file']"))
          .sendKeys(replacement.toString());
      click("#review-correction-form button[value='PUBLISH']");
      mainContains("Đã đính chính lần 1");

      signIn("an.demo", student);
      mainContains("dinh-chinh.pdf");
      assertTrue(!browser.findElement(By.tagName("main")).getText().contains("ban-dau.pdf"));
      Object code = ((JavascriptExecutor) browser).executeAsyncScript(
          "fetch(arguments[0]).then(r => arguments[1](r.status));", oldFile);
      assertTrue(Long.valueOf(404L).equals(code), "Liên kết tài liệu cũ trả về " + code);
      Thread.sleep(pause);
    } finally {
      java.nio.file.Files.deleteIfExists(replacement);
      java.nio.file.Files.deleteIfExists(original);
      java.nio.file.Files.deleteIfExists(directory);
    }
  }

  @Test
  public void newProcedureGuideAndValidationPreserveTheApplication() throws InterruptedException {
    signIn("an.demo", "/student/guides");
    fill("input[name='q']", "Xác nhận sinh viên để vay vốn");
    click("form.portal-filter button");
    click("details.guide-item summary");
    click(".guide-body a[href*='/student/procedures']");
    click("form:has(input[name='procedureId'][value='xac-nhan-vay-von']) button[type='submit']");
    wait.until(ExpectedConditions.urlMatches("/student/applications/\\d+$"));
    String applicationUrl = browser.getCurrentUrl();
    fill("#purpose", "Xin giấy xác nhận để bổ sung hồ sơ vay vốn.");
    fill("#details", "Đơn vị tiếp nhận cần xác nhận đang theo học.");
    click("label.choice-option:has(input[name='delivery'][value='CAMPUS'])");
    click("#application-form button[value='submit']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector("#field-recipient[aria-invalid='true']")));
    assertTrue(browser.findElement(By.cssSelector("input[name='delivery'][value='CAMPUS']")).isSelected());
    assertTrue(browser.findElement(By.id("purpose")).getDomProperty("value").contains("vay vốn"));

    fill("#field-recipient", "Đơn vị hỗ trợ vay vốn mô phỏng");
    fill("#field-copies", "0");
    click("#application-form button[value='submit']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector("#field-copies[aria-invalid='true']")));

    fill("#field-copies", "1");
    click("#application-form button[value='submit']");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.id("application-form")));
    assertTrue(browser.getCurrentUrl().equals(applicationUrl));
    click("form[action$='/cancel'] button");
    wait.until(ExpectedConditions.alertIsPresent()).accept();
    wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector("form[action$='/cancel']")));
    Thread.sleep(pause);
  }

  private void selectProcessingAction(String action) throws InterruptedException {
    click("[data-processing-action='" + action + "']");
  }

  private void lookupAtCounter(String reference) throws InterruptedException {
    fill("#counter-lookup input[name='applicationId']", reference);
    fill("#counter-lookup input[name='studentCode']", "SV20260001");
    click("#counter-lookup button[type='submit']");
    wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("counter-match")));
  }

  private String createRequest() throws InterruptedException {
    signIn("an.demo", "/student/cases/new");
    choose("serviceId", option -> "sv1".equals(option.getDomProperty("value")));
    if (!"cs1".equals(browser.findElement(By.id("campusId")).getDomProperty("value"))) {
      choose("campusId", option -> "cs1".equals(option.getDomProperty("value")));
    }
    fill("#subject", "Selenium TestNG " + UUID.randomUUID().toString().substring(0, 8));
    fill("#summary", "Em cần hướng dẫn xin giấy xác nhận để nộp cho đơn vị thực tập.");
    click("form[action='/student/cases'] button[type='submit']");
    wait.until(ExpectedConditions.urlMatches("/student/cases/\\d+$"));
    String url = browser.getCurrentUrl();
    String id = url.substring(url.lastIndexOf('/') + 1);
    System.out.println("Yêu cầu kiểm thử YC-" + id);
    return id;
  }

  private void signIn(String username, String destination) throws InterruptedException {
    loginAs(username);
    open(destination);
    assertTrue(browser.getCurrentUrl().endsWith(destination), "Không mở được dưới vai trò " + username);
  }

  private void loginAs(String username) throws InterruptedException {
    open("/login");
    browser.manage().deleteAllCookies();
    open("/login");
    fill("#username", username);
    fill("#password", password);
    click("form[action='/login'] button[type='submit']");
    wait.until(ExpectedConditions.not(ExpectedConditions.urlMatches("/login(?:\\?.*)?$")));
  }

  private void sendChat(String path, String message) throws InterruptedException {
    open(path + "/chat");
    fill("textarea[name='body']", message);
    click("form[action$='/chat'] button[type='submit']");
    mainContains(message);
  }

  private void transition(String status) throws InterruptedException {
    click("button[name='status'][value='" + status + "']");
  }

  private void status(String state) throws InterruptedException {
    WebElement badge = wait.until(ExpectedConditions.visibilityOfElementLocated(
        By.cssSelector(".status-" + state)));
    show(badge);
    System.out.println("Trạng thái: " + badge.getText());
  }

  private void choose(String id, java.util.function.Predicate<WebElement> matches)
      throws InterruptedException {
    WebElement select = browser.findElement(By.id(id));
    var options = new Select(select).getOptions();
    for (int index = 0; index < options.size(); index++) {
      if (matches.test(options.get(index))) {
        WebElement wrapper = select.findElement(By.xpath("./../.."));
        WebElement trigger = wrapper.findElement(By.cssSelector(".select-trigger"));
        show(trigger);
        trigger.click();
        WebElement option = wait.until(ExpectedConditions.elementToBeClickable(
            wrapper.findElements(By.cssSelector(".select-option")).get(index)));
        option.click();
        return;
      }
    }
    throw new AssertionError("Không tìm thấy lựa chọn cho " + id);
  }

  private void click(String selector) throws InterruptedException {
    WebElement element = wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(selector)));
    show(element);
    element.click();
  }

  private void fill(String selector, String value) throws InterruptedException {
    WebElement field = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(selector)));
    show(field);
    field.clear();
    field.sendKeys(value);
  }

  private void show(WebElement element) throws InterruptedException {
    ((JavascriptExecutor) browser).executeScript(
        "arguments[0].scrollIntoView({block:'center', behavior:'smooth'});", element);
    Thread.sleep(pause);
  }

  private void mainContains(String text) {
    wait.until(ExpectedConditions.textToBePresentInElementLocated(By.tagName("main"), text));
  }

  private void open(String path) {
    browser.get(baseUrl + path);
  }
}
