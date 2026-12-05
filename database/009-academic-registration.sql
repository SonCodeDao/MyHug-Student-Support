-- Run after 008-department-manager-result-files.sql.
USE [MyHug];


GO
SET
ANSI_NULLS ON;


SET
QUOTED_IDENTIFIER ON;


GO DECLARE @dropTermConstraints nvarchar(max) = N'';


SELECT
    @dropTermConstraints = @dropTermConstraints + N'ALTER TABLE dbo.AcademicTerms DROP CONSTRAINT ' + QUOTENAME(cc.name) + N';'
FROM
    sys.check_constraints cc
WHERE
    cc.parent_object_id = OBJECT_ID(N'dbo.AcademicTerms')
    AND cc.definition LIKE N'%CLOSED%'
    AND cc.definition LIKE N'%CURRENT%'
    AND cc.definition LIKE N'%UPCOMING%'
    AND (
        cc.name <> N'CK_AcademicTerms_Status'
        OR cc.definition NOT LIKE N'%REGISTRATION%'
    );


IF LEN(@dropTermConstraints) > 0 EXEC sys.sp_executesql @dropTermConstraints;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.check_constraints
    WHERE
        name = N'CK_AcademicTerms_Status'
        AND parent_object_id = OBJECT_ID(N'dbo.AcademicTerms')
)
ALTER TABLE dbo.AcademicTerms
ADD CONSTRAINT CK_AcademicTerms_Status CHECK (
    Status IN (
        N'CLOSED',
        N'CURRENT',
        N'UPCOMING',
        N'REGISTRATION'
    )
);


GO IF OBJECT_ID(N'dbo.AcademicSections', N'U') IS NULL
CREATE TABLE dbo.AcademicSections (
    SectionCode NVARCHAR(32) NOT NULL PRIMARY KEY,
    CourseCode NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicCourses (CourseCode),
    TermId NVARCHAR(20) NOT NULL REFERENCES dbo.AcademicTerms (TermId),
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    DayOfWeek INT NOT NULL CHECK (DayOfWeek BETWEEN 1 AND 7),
    StartsAt TIME(0) NOT NULL,
    EndsAt TIME(0) NOT NULL,
    Room NVARCHAR(60) NOT NULL,
    Lecturer NVARCHAR(120) NOT NULL,
    Capacity INT NOT NULL CHECK (Capacity BETWEEN 1 AND 120),
    Active BIT NOT NULL CONSTRAINT DF_AcademicSections_Active DEFAULT 1,
    CHECK (EndsAt > StartsAt)
);


GO IF OBJECT_ID(N'dbo.AcademicCourseRegistrations', N'U') IS NULL
CREATE TABLE dbo.AcademicCourseRegistrations (
    RegistrationId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    StudentCode NVARCHAR(30) NOT NULL REFERENCES dbo.AcademicStudents (StudentCode),
    TermId NVARCHAR(20) NOT NULL,
    SectionCode NVARCHAR(32) NOT NULL REFERENCES dbo.AcademicSections (SectionCode),
    CreatedAt DATETIME2(0) NOT NULL,
    Status NVARCHAR(16) NOT NULL CHECK (Status IN (N'ENROLLED', N'DROPPED')),
    CONSTRAINT FK_AcademicCourseRegistrations_Term FOREIGN KEY (TermId) REFERENCES dbo.AcademicTerms (TermId)
);


GO IF COL_LENGTH(N'dbo.AcademicCourseRegistrations', N'TermId') IS NULL
ALTER TABLE dbo.AcademicCourseRegistrations
ADD TermId NVARCHAR(20) NULL;


GO
UPDATE r
SET
    TermId = s.TermId
FROM
    dbo.AcademicCourseRegistrations r
    JOIN dbo.AcademicSections s ON s.SectionCode = r.SectionCode
WHERE
    r.TermId IS NULL;


IF EXISTS (
    SELECT
        1
    FROM
        dbo.AcademicCourseRegistrations
    WHERE
        TermId IS NULL
) THROW 50009,
'AcademicCourseRegistrations contains rows without a section term.',
1;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.foreign_keys
    WHERE
        name = N'FK_AcademicCourseRegistrations_Term'
)
ALTER TABLE dbo.AcademicCourseRegistrations
ADD CONSTRAINT FK_AcademicCourseRegistrations_Term FOREIGN KEY (TermId) REFERENCES dbo.AcademicTerms (TermId);


ALTER TABLE dbo.AcademicCourseRegistrations
ALTER COLUMN TermId NVARCHAR(20) NOT NULL;


GO IF OBJECT_ID(N'dbo.AcademicScheduleChangeRequests', N'U') IS NULL
CREATE TABLE dbo.AcademicScheduleChangeRequests (
    RequestId BIGINT IDENTITY(1, 1) NOT NULL PRIMARY KEY,
    RegistrationId BIGINT NOT NULL REFERENCES dbo.AcademicCourseRegistrations (RegistrationId),
    StudentCode NVARCHAR(30) NOT NULL REFERENCES dbo.AcademicStudents (StudentCode),
    FromSectionCode NVARCHAR(32) NOT NULL REFERENCES dbo.AcademicSections (SectionCode),
    ToSectionCode NVARCHAR(32) NOT NULL REFERENCES dbo.AcademicSections (SectionCode),
    Reason NVARCHAR(500) NOT NULL,
    Status NVARCHAR(16) NOT NULL CHECK (Status IN (N'PENDING', N'APPROVED', N'REJECTED')),
    CreatedAt DATETIME2(0) NOT NULL,
    DecidedAt DATETIME2(0) NULL,
    ReviewerAccountId BIGINT NULL REFERENCES dbo.Accounts (AccountId),
    DecisionNote NVARCHAR(500) NULL,
    CHECK (FromSectionCode <> ToSectionCode)
);


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_AcademicSections_TermCampusCourse'
        AND object_id = OBJECT_ID(N'dbo.AcademicSections')
)
CREATE INDEX IX_AcademicSections_TermCampusCourse ON dbo.AcademicSections (TermId, CampusId, CourseCode, DayOfWeek, StartsAt);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_AcademicRegistration_Student'
        AND object_id = OBJECT_ID(N'dbo.AcademicCourseRegistrations')
)
CREATE INDEX IX_AcademicRegistration_Student ON dbo.AcademicCourseRegistrations (StudentCode, Status, CreatedAt);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_AcademicRegistration_Section'
        AND object_id = OBJECT_ID(N'dbo.AcademicCourseRegistrations')
)
CREATE INDEX IX_AcademicRegistration_Section ON dbo.AcademicCourseRegistrations (SectionCode, Status);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_AcademicScheduleChange_Status'
        AND object_id = OBJECT_ID(N'dbo.AcademicScheduleChangeRequests')
)
CREATE INDEX IX_AcademicScheduleChange_Status ON dbo.AcademicScheduleChangeRequests (Status, CreatedAt);


GO
