# /// script
# requires-python = ">=3.11"
# dependencies = ["selenium>=4,<5"]
# ///
import argparse
import os
import re
import time
from datetime import datetime

from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.support import expected_conditions as condition
from selenium.webdriver.support.ui import WebDriverWait


def run(browser, base_url, pause, password):
    wait = WebDriverWait(browser, 15)

    def step(label):
        print(label, flush=True)
        browser.execute_script(
            """
            const old = document.getElementById("selenium-demo-step");
            if (old) old.remove();
            const banner = document.createElement("div");
            banner.id = "selenium-demo-step";
            banner.setAttribute("role", "status");
            banner.textContent = arguments[0];
            Object.assign(banner.style, {
              position: "fixed", right: "20px", bottom: "20px", zIndex: "2147483647",
              maxWidth: "min(560px, calc(100vw - 40px))", padding: "14px 20px",
              borderRadius: "8px", background: "#162235", color: "#fff",
              boxShadow: "0 4px 16px #0005", font: "600 18px system-ui", pointerEvents: "none"
            });
            document.body.appendChild(banner);
            """,
            label,
        )
        time.sleep(pause)

    def open_page(path):
        browser.get(base_url + path)

    def highlight(element):
        browser.execute_script(
            """
            const node = arguments[0];
            node.scrollIntoView({behavior: "smooth", block: "center"});
            const oldOutline = node.style.outline;
            node.style.outline = "3px solid #df841a";
            setTimeout(() => { node.style.outline = oldOutline; }, 1800);
            """,
            element,
        )
        time.sleep(min(pause, 1.2))

    def click(selector):
        element = wait.until(condition.element_to_be_clickable((By.CSS_SELECTOR, selector)))
        highlight(element)
        element.click()

    def fill(selector, value):
        field = wait.until(condition.visibility_of_element_located((By.CSS_SELECTOR, selector)))
        highlight(field)
        field.clear()
        field.send_keys(value)

    def choose(field_id, value=None, label=None):
        select = browser.find_element(By.ID, field_id)
        options = select.find_elements(By.TAG_NAME, "option")
        index = next(
            i for i, option in enumerate(options)
            if (label in option.get_attribute("textContent") if label else option.get_attribute("value") == value)
        )
        wrapper = select.find_element(By.XPATH, "./../..")
        trigger = wrapper.find_element(By.CSS_SELECTOR, ".select-trigger")
        highlight(trigger)
        trigger.click()
        choices = wrapper.find_elements(By.CSS_SELECTOR, ".select-option")
        choices[index].click()

    def sign_in(username, destination):
        open_page("/login")
        browser.delete_all_cookies()
        open_page("/login?next=" + destination)
        fill("#username", username)
        fill("#password", password)
        click('form[action="/login"] button[type="submit"]')
        wait.until(lambda driver: driver.current_url.split("?")[0] != base_url + "/login")
        open_page(destination)
        step(f"Đăng nhập {username}")

    def status(expected):
        badge = wait.until(condition.visibility_of_element_located((By.CSS_SELECTOR, ".status-" + expected)))
        highlight(badge)

    def send_chat(path, message, needs_info=False):
        open_page(path + "/chat")
        fill('textarea[name="body"]', message)
        if needs_info:
            click('[name="requestMoreInfo"]')
        click('form[action$="/chat"] button[type="submit"]')
        wait.until(condition.text_to_be_present_in_element((By.TAG_NAME, "main"), message))

    sign_in("an.demo", "/student/cases/new")
    title = "SELENIUM " + datetime.now().strftime("%Y%m%d-%H%M%S")
    choose("serviceId", "sv1")
    if browser.find_element(By.ID, "campusId").get_attribute("value") != "cs1":
        choose("campusId", "cs1")
    fill("#subject", title)
    fill("#summary", "Em cần hướng dẫn xin giấy xác nhận để nộp cho đơn vị thực tập.")
    step("Sinh viên điền yêu cầu")
    click('form[action="/student/cases"] button[type="submit"]')
    wait.until(condition.url_matches(r"/student/cases/\d+$"))
    case_id = re.search(r"/(\d+)$", browser.current_url).group(1)
    student_path = f"/student/cases/{case_id}"
    staff_path = f"/staff/cases/{case_id}"
    step(f"Đã tạo yêu cầu YC-{case_id}")

    sign_in("nam.demo", staff_path)
    click('button[name="status"][value="IN_PROGRESS"]')
    status("in_progress")
    send_chat(staff_path, "Mình đã nhận được yêu cầu của bạn.")
    open_page(staff_path)
    status("in_progress")
    step("Tin nhắn thường giữ trạng thái Đang xử lý")
    send_chat(staff_path, "Bạn cho mình tên đơn vị thực tập nhé.", needs_info=True)
    open_page(staff_path)
    status("waiting_student")
    step("Yêu cầu bổ sung chuyển sang Chờ sinh viên")

    sign_in("an.demo", student_path)
    send_chat(student_path, "Em nộp cho đơn vị thực tập MyHug Demo.")
    open_page(student_path)
    status("in_progress")
    step("Sinh viên phản hồi, yêu cầu trở về Đang xử lý")

    sign_in("khang.demo", staff_path)
    wait.until(condition.url_contains("/access-denied"))
    step("Nhân viên khác cùng cơ sở không mở được yêu cầu đã có người phụ trách")

    sign_in("nam.demo", staff_path)
    choose("case-assignee", label="Võ Minh Khang")
    click('form[action$="/assign"] button[type="submit"]')
    wait.until(condition.text_to_be_present_in_element((By.TAG_NAME, "main"), "Chờ xác nhận bàn giao"))
    step("Nam gửi bàn giao. Hồ sơ vẫn do Nam phụ trách")

    sign_in("khang.demo", staff_path)
    click('form[action$="/handoff/accept"] button[type="submit"]')
    wait.until(condition.invisibility_of_element_located((By.CSS_SELECTOR, 'form[action$="/handoff/accept"]')))
    step("Khang xác nhận và trở thành người phụ trách")

    sign_in("nam.demo", staff_path)
    wait.until(condition.url_contains("/access-denied"))
    step("Nam không còn mở được yêu cầu sau khi bàn giao")

    sign_in("khang.demo", staff_path)
    send_chat(staff_path, "Đã kiểm tra đủ thông tin. Hồ sơ đủ điều kiện cấp giấy xác nhận.")
    open_page(staff_path)
    click('button[name="status"][value="APPROVAL_PENDING"]')
    status("approval_pending")
    step("Khang gửi kết quả để quản lý duyệt")

    sign_in("thu.demo", staff_path)
    click(".case-review-approve-form button[type='submit']")
    status("resolved")
    step("Quản lý Công tác sinh viên duyệt kết quả")

    sign_in("an.demo", student_path)
    status("resolved")
    step(f"PASS · Sinh viên xem được kết quả YC-{case_id}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Chạy Selenium trực quan trên MyHug demo.")
    parser.add_argument("--url", default="http://localhost:8093")
    parser.add_argument("--pause", type=float, default=2, help="Số giây nghỉ sau mỗi bước")
    args = parser.parse_args()
    with webdriver.Chrome() as driver:
        driver.maximize_window()
        run(driver, args.url.rstrip("/"), max(0, args.pause), os.getenv("MYHUG_SEL_PASSWORD", "123"))
        time.sleep(max(0, args.pause) * 2)
