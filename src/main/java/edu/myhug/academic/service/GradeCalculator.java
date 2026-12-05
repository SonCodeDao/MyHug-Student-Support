package edu.myhug.academic.service;

import edu.myhug.academic.domain.AcademicCourse;
import edu.myhug.academic.domain.AcademicEnrollment;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** The fictional MH-2026 assessment policy. No database writes or AI arithmetic. */
@Service
public class GradeCalculator {
    public Result calculate(
            BigDecimal coursework, BigDecimal exam, BigDecimal attendance, AcademicCourse course) {
        range(coursework, BigDecimal.TEN, "Điểm quá trình");
        range(exam, BigDecimal.TEN, "Điểm thi");
        range(attendance, new BigDecimal("100"), "Chuyên cần");
        if (course == null
                || course.getCredits() < 1
                || course.getCredits() > 6
                || course.getCourseworkWeight() == null
                || course.getExamWeight() == null
                || course.getCourseworkWeight()
                                .add(course.getExamWeight())
                                .compareTo(BigDecimal.ONE)
                        != 0) throw new IllegalArgumentException("Trọng số học phần không hợp lệ.");
        BigDecimal total =
                coursework
                        .multiply(course.getCourseworkWeight())
                        .add(exam.multiply(course.getExamWeight()))
                        .setScale(1, RoundingMode.HALF_UP);
        String reason =
                attendance.compareTo(new BigDecimal("80")) < 0
                        ? "Chuyên cần dưới 80%"
                        : exam.compareTo(new BigDecimal("4")) < 0
                                ? "Điểm thi dưới 4,0"
                                : total.compareTo(new BigDecimal("5")) < 0
                                        ? "Tổng kết dưới 5,0"
                                        : "Đạt học phần";
        boolean passed = reason.equals("Đạt học phần");
        String letter =
                !passed
                        ? "F"
                        : total.compareTo(new BigDecimal("8.5")) >= 0
                                ? "A"
                                : total.compareTo(new BigDecimal("8")) >= 0
                                        ? "B+"
                                        : total.compareTo(new BigDecimal("7")) >= 0
                                                ? "B"
                                                : total.compareTo(new BigDecimal("6.5")) >= 0
                                                        ? "C+"
                                                        : total.compareTo(new BigDecimal("5.5"))
                                                                        >= 0
                                                                ? "C"
                                                                : "D";
        BigDecimal points =
                new BigDecimal(
                        switch (letter) {
                            case "A" -> "4.0";
                            case "B+" -> "3.5";
                            case "B" -> "3.0";
                            case "C+" -> "2.5";
                            case "C" -> "2.0";
                            case "D" -> "1.0";
                            default -> "0.0";
                        });
        return new Result(total, letter, points, passed, reason);
    }

    public Summary summarize(
            List<AcademicEnrollment> enrollments, Map<String, AcademicCourse> courses) {
        Map<String, ResultWithCredits> best = new HashMap<>();
        int pending = 0;
        for (var enrollment : enrollments) {
            var course = courses.get(enrollment.getCourseCode());
            if (course == null) continue;
            if (enrollment.getStatus().equals("IN_PROGRESS")) {
                pending += course.getCredits();
                continue;
            }
            if (!enrollment.getStatus().equals("COMPLETED")) continue;
            var result =
                    calculate(
                            enrollment.getCourseworkScore(),
                            enrollment.getExamScore(),
                            enrollment.getAttendance(),
                            course);
            var candidate = new ResultWithCredits(result, course.getCredits());
            best.merge(
                    course.getCourseCode(),
                    candidate,
                    (old, next) -> compare(old.result(), next.result()) >= 0 ? old : next);
        }
        int attempted = 0, earned = 0, failed = 0;
        BigDecimal weighted4 = BigDecimal.ZERO, weighted10 = BigDecimal.ZERO;
        for (var item : best.values()) {
            attempted += item.credits();
            if (item.result().passed()) earned += item.credits();
            else failed++;
            weighted4 =
                    weighted4.add(
                            item.result().points().multiply(BigDecimal.valueOf(item.credits())));
            weighted10 =
                    weighted10.add(
                            item.result().total().multiply(BigDecimal.valueOf(item.credits())));
        }
        return new Summary(
                attempted == 0
                        ? null
                        : weighted4.divide(BigDecimal.valueOf(attempted), 2, RoundingMode.HALF_UP),
                attempted == 0
                        ? null
                        : weighted10.divide(BigDecimal.valueOf(attempted), 2, RoundingMode.HALF_UP),
                earned,
                attempted,
                pending,
                failed);
    }

    private int compare(Result first, Result second) {
        if (first.passed() != second.passed()) return first.passed() ? 1 : -1;
        return first.total().compareTo(second.total());
    }

    private void range(BigDecimal value, BigDecimal max, String field) {
        if (value == null || value.signum() < 0 || value.compareTo(max) > 0 || value.scale() > 2)
            throw new IllegalArgumentException(
                    field
                            + " phải trong khoảng 0–"
                            + max.toPlainString()
                            + ", tối đa 2 chữ số thập phân.");
    }

    public record Result(
            BigDecimal total, String letter, BigDecimal points, boolean passed, String reason) {}

    public record Summary(
            BigDecimal gpa4,
            BigDecimal gpa10,
            int earnedCredits,
            int attemptedCredits,
            int pendingCredits,
            int failedCourses) {}

    private record ResultWithCredits(Result result, int credits) {}
}
