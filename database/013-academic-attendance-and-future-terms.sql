USE [MyHug];


GO IF COL_LENGTH(N'dbo.AcademicEnrollments', N'SessionsHeld') IS NULL
ALTER TABLE dbo.AcademicEnrollments
ADD SessionsHeld INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsHeld DEFAULT (0)
WITH
VALUES;


GO IF COL_LENGTH(N'dbo.AcademicEnrollments', N'SessionsAttended') IS NULL
ALTER TABLE dbo.AcademicEnrollments
ADD SessionsAttended INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsAttended DEFAULT (0)
WITH
VALUES;


GO IF COL_LENGTH(N'dbo.AcademicEnrollments', N'SessionsAbsent') IS NULL
ALTER TABLE dbo.AcademicEnrollments
ADD SessionsAbsent INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsAbsent DEFAULT (0)
WITH
VALUES;


GO
WITH
    Counts AS (
        SELECT
            EnrollmentId,
            CASE
                WHEN Status = 'IN_PROGRESS' THEN 8
                ELSE 15
            END AS Held,
            CAST(
                ROUND(
                    CASE
                        WHEN Status = 'IN_PROGRESS' THEN 8
                        ELSE 15
                    END * Attendance / 100.0,
                    0
                ) AS INT
            ) AS Attended
        FROM
            dbo.AcademicEnrollments
    )
UPDATE enrollment
SET
    SessionsHeld = counts.Held,
    SessionsAttended = counts.Attended,
    SessionsAbsent = counts.Held - counts.Attended,
    Attendance = CAST(
        100.0 * counts.Attended / NULLIF(counts.Held, 0) AS DECIMAL(5, 2)
    )
FROM
    dbo.AcademicEnrollments enrollment
    JOIN Counts counts ON counts.EnrollmentId = enrollment.EnrollmentId;


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.check_constraints
    WHERE
        name = N'CK_AcademicEnrollments_AttendanceCounts'
)
ALTER TABLE dbo.AcademicEnrollments
ADD CONSTRAINT CK_AcademicEnrollments_AttendanceCounts CHECK (
    SessionsHeld >= 0
    AND SessionsAttended >= 0
    AND SessionsAbsent >= 0
    AND SessionsAttended + SessionsAbsent = SessionsHeld
);


GO
