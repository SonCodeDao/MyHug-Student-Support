-- Run after myhug.sql: sqlcmd -S localhost -E -C -f 65001 -b -i database/002-academic.sql
-- Additive schema for the fictional MyHug University. Demo rows are seeded by the local application.
USE [MyHug];


GO
SET
ANSI_NULLS ON;


SET
QUOTED_IDENTIFIER ON;


GO IF OBJECT_ID(N'dbo.AcademicPrograms', N'U') IS NULL
CREATE TABLE dbo.AcademicPrograms (
    ProgramId NVARCHAR(20) NOT NULL PRIMARY KEY,
    Name NVARCHAR(150) NOT NULL,
    Department NVARCHAR(100) NOT NULL,
    Description NVARCHAR(1200) NOT NULL,
    GraduationCredits INT NOT NULL CHECK (GraduationCredits BETWEEN 60 AND 180)
);


GO IF OBJECT_ID(N'dbo.AcademicTerms', N'U') IS NULL
CREATE TABLE dbo.AcademicTerms (
    TermId NVARCHAR(20) NOT NULL PRIMARY KEY,
    Name NVARCHAR(100) NOT NULL,
    StartsOn DATE NOT NULL,
    EndsOn DATE NOT NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT CK_AcademicTerms_Status CHECK (
        Status IN ('CLOSED', 'CURRENT', 'UPCOMING', 'REGISTRATION')
    ),
    CHECK (EndsOn > StartsOn)
);


GO IF OBJECT_ID(N'dbo.AcademicStudents', N'U') IS NULL
CREATE TABLE dbo.AcademicStudents (
    StudentCode NVARCHAR(30) NOT NULL PRIMARY KEY,
    AccountId BIGINT NULL REFERENCES dbo.Accounts (AccountId),
    FullName NVARCHAR(120) NOT NULL,
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    ProgramId NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicPrograms (ProgramId),
    ClassName NVARCHAR(30) NOT NULL,
    Cohort NVARCHAR(30) NOT NULL
);


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = 'UX_AcademicStudents_Account'
        AND object_id = OBJECT_ID('dbo.AcademicStudents')
)
CREATE UNIQUE INDEX UX_AcademicStudents_Account ON dbo.AcademicStudents (AccountId)
WHERE
    AccountId IS NOT NULL;


GO IF OBJECT_ID(N'dbo.AcademicCourses', N'U') IS NULL
CREATE TABLE dbo.AcademicCourses (
    CourseCode NVARCHAR(20) NOT NULL PRIMARY KEY,
    ProgramId NVARCHAR(20) NULL REFERENCES dbo.AcademicPrograms (ProgramId),
    Name NVARCHAR(160) NOT NULL,
    Credits INT NOT NULL CHECK (Credits BETWEEN 1 AND 6),
    CourseworkWeight DECIMAL(4, 2) NOT NULL,
    ExamWeight DECIMAL(4, 2) NOT NULL,
    PrerequisiteCode NVARCHAR(20) NULL REFERENCES dbo.AcademicCourses (CourseCode),
    Description NVARCHAR(1200) NOT NULL,
    CHECK (
        CourseworkWeight > 0
        AND ExamWeight > 0
        AND CourseworkWeight + ExamWeight = 1
    )
);


GO IF OBJECT_ID(N'dbo.AcademicEnrollments', N'U') IS NULL
CREATE TABLE dbo.AcademicEnrollments (
    EnrollmentId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    StudentCode NVARCHAR(30) NOT NULL REFERENCES dbo.AcademicStudents (StudentCode),
    TermId NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicTerms (TermId),
    CourseCode NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicCourses (CourseCode),
    Attempt INT NOT NULL DEFAULT 1 CHECK (Attempt BETWEEN 1 AND 10),
    Status NVARCHAR(20) NOT NULL CHECK (
        Status IN ('COMPLETED', 'IN_PROGRESS', 'WITHDRAWN')
    ),
    CourseworkScore DECIMAL(4, 2) NULL CHECK (CourseworkScore BETWEEN 0 AND 10),
    ExamScore DECIMAL(4, 2) NULL CHECK (ExamScore BETWEEN 0 AND 10),
    Attendance DECIMAL(5, 2) NOT NULL CHECK (Attendance BETWEEN 0 AND 100),
    SessionsHeld INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsHeld DEFAULT (0),
    SessionsAttended INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsAttended DEFAULT (0),
    SessionsAbsent INT NOT NULL CONSTRAINT DF_AcademicEnrollments_SessionsAbsent DEFAULT (0),
    CONSTRAINT UQ_AcademicEnrollment UNIQUE (StudentCode, TermId, CourseCode, Attempt),
    CONSTRAINT CK_AcademicEnrollments_AttendanceCounts CHECK (
        SessionsHeld >= 0
        AND SessionsAttended >= 0
        AND SessionsAbsent >= 0
        AND SessionsAttended + SessionsAbsent = SessionsHeld
    ),
    CHECK (
        Status <> 'COMPLETED'
        OR (
            CourseworkScore IS NOT NULL
            AND ExamScore IS NOT NULL
        )
    )
);


GO IF OBJECT_ID(N'dbo.AcademicSessions', N'U') IS NULL
CREATE TABLE dbo.AcademicSessions (
    SessionId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    ClassName NVARCHAR(30) NOT NULL,
    CourseCode NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicCourses (CourseCode),
    TermId NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicTerms (TermId),
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    StartsAt DATETIME2(0) NOT NULL,
    EndsAt DATETIME2(0) NOT NULL,
    Room NVARCHAR(60) NOT NULL,
    Lecturer NVARCHAR(120) NOT NULL,
    CONSTRAINT UQ_AcademicSession UNIQUE (ClassName, StartsAt),
    CHECK (EndsAt > StartsAt)
);


GO IF OBJECT_ID(N'dbo.StudentCharges', N'U') IS NULL
CREATE TABLE dbo.StudentCharges (
    ChargeId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    StudentCode NVARCHAR(30) NOT NULL REFERENCES dbo.AcademicStudents (StudentCode),
    TermId NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicTerms (TermId),
    Description NVARCHAR(200) NOT NULL,
    Amount DECIMAL(14, 0) NOT NULL CHECK (Amount >= 0),
    PaidAmount DECIMAL(14, 0) NOT NULL CHECK (PaidAmount >= 0),
    DueOn DATE NOT NULL,
    CONSTRAINT UQ_StudentCharge UNIQUE (StudentCode, TermId),
    CHECK (PaidAmount <= Amount)
);


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = 'IX_Enrollment_StudentTerm'
        AND object_id = OBJECT_ID('dbo.AcademicEnrollments')
)
CREATE INDEX IX_Enrollment_StudentTerm ON dbo.AcademicEnrollments (StudentCode, TermId);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = 'IX_Session_ClassCampusDate'
        AND object_id = OBJECT_ID('dbo.AcademicSessions')
)
CREATE INDEX IX_Session_ClassCampusDate ON dbo.AcademicSessions (ClassName, CampusId, StartsAt);


GO IF OBJECT_ID('dbo.CK_Messages_Provider', 'C') IS NOT NULL
ALTER TABLE dbo.Messages DROP CONSTRAINT CK_Messages_Provider;


ALTER TABLE dbo.Messages
ADD CONSTRAINT CK_Messages_Provider CHECK (
    Provider IS NULL
    OR Provider IN (
        'GEMINI',
        'GEMINI_ACADEMIC',
        'SIMULATED',
        'ACADEMIC',
        'POLICY',
        'LOCAL'
    )
);


IF OBJECT_ID('dbo.CK_Conversations_Status', 'C') IS NOT NULL
ALTER TABLE dbo.Conversations DROP CONSTRAINT CK_Conversations_Status;


ALTER TABLE dbo.Conversations
ADD CONSTRAINT CK_Conversations_Status CHECK (
    Status IN ('ACTIVE', 'ESCALATED', 'CLOSED', 'ARCHIVED')
);


GO
