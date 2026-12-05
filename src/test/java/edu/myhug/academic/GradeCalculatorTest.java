package edu.myhug.academic;

import static org.junit.jupiter.api.Assertions.*;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.service.GradeCalculator;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

class GradeCalculatorTest {
    final GradeCalculator calculator = new GradeCalculator();

    AcademicCourse course() {
        var c = new AcademicCourse();
        c.setCourseCode("JAV203");
        c.setCredits(4);
        c.setCourseworkWeight(new BigDecimal("0.4"));
        c.setExamWeight(new BigDecimal("0.6"));
        return c;
    }

    GradeCalculator.Result result(String cw, String exam, String attendance) {
        return calculator.calculate(
                new BigDecimal(cw), new BigDecimal(exam), new BigDecimal(attendance), course());
    }

    @Test
    void weightsRoundingExamAndAttendanceBoundaries() {
        assertEquals(new BigDecimal("7.4"), result("8", "7", "100").total());
        assertEquals("B", result("8", "7", "100").letter());
        assertTrue(result("5", "5", "80").passed());
        assertFalse(result("10", "3.99", "100").passed());
        assertFalse(result("10", "10", "79.99").passed());
        assertEquals("A", result("8.5", "8.5", "100").letter());
        assertEquals("D", result("4.95", "4.95", "100").letter());
    }

    @Test
    void invalidScoresRejected() {
        for (String v : List.of("-1", "11", "1.001"))
            assertThrows(IllegalArgumentException.class, () -> result(v, "5", "100"));
        assertThrows(IllegalArgumentException.class, () -> result("5", "5", "101"));
    }

    @Test
    void retakesCountOnceAndPendingGradesNotInvented() {
        var a = enrollment("JAV203", "COMPLETED", "9", "3");
        var b = enrollment("JAV203", "COMPLETED", "8", "8");
        var pending = enrollment("WEB301", "IN_PROGRESS", null, null);
        var c = new AcademicCourse();
        c.setCourseCode("WEB301");
        c.setCredits(4);
        var s =
                calculator.summarize(
                        List.of(a, b, pending), Map.of("JAV203", course(), "WEB301", c));
        assertEquals(4, s.earnedCredits());
        assertEquals(4, s.attemptedCredits());
        assertEquals(4, s.pendingCredits());
        assertEquals(0, s.failedCourses());
        assertEquals(new BigDecimal("3.50"), s.gpa4());
        assertNull(calculator.summarize(List.of(), Map.of()).gpa4());
    }

    AcademicEnrollment enrollment(String code, String status, String cw, String exam) {
        var e = new AcademicEnrollment();
        e.setCourseCode(code);
        e.setStatus(status);
        e.setCourseworkScore(cw == null ? null : new BigDecimal(cw));
        e.setExamScore(exam == null ? null : new BigDecimal(exam));
        e.setAttendance(new BigDecimal("100"));
        return e;
    }
}
