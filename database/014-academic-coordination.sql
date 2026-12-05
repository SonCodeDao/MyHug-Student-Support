USE [MyHug];

GO
IF COL_LENGTH(N'dbo.AcademicSessions', N'LecturerAccountId') IS NULL
    ALTER TABLE dbo.AcademicSessions ADD LecturerAccountId BIGINT NULL;

GO
IF NOT EXISTS (
    SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_AcademicSessions_LecturerAccount'
)
    ALTER TABLE dbo.AcademicSessions
    ADD CONSTRAINT FK_AcademicSessions_LecturerAccount
        FOREIGN KEY (LecturerAccountId) REFERENCES dbo.Accounts (AccountId);

GO
IF COL_LENGTH(N'dbo.AcademicSessions', N'Status') IS NULL
    ALTER TABLE dbo.AcademicSessions
    ADD Status NVARCHAR(20) NOT NULL
        CONSTRAINT DF_AcademicSessions_Status DEFAULT (N'SCHEDULED') WITH VALUES;

GO
IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.Accounts')
      AND name = N'CK_Accounts_Role'
      AND definition NOT LIKE N'%LECTURER%'
)
    ALTER TABLE dbo.Accounts DROP CONSTRAINT CK_Accounts_Role;

GO
IF NOT EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.Accounts')
      AND name = N'CK_Accounts_Role'
)
    ALTER TABLE dbo.Accounts WITH CHECK
    ADD CONSTRAINT CK_Accounts_Role CHECK (
        Role IN (
            N'STUDENT', N'LECTURER', N'STAFF', N'SUPERVISOR',
            N'DEPARTMENT_MANAGER', N'ADMIN'
        )
    );

GO
IF OBJECT_ID(N'dbo.AcademicAttendanceRecords', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.AcademicAttendanceRecords (
        AttendanceId BIGINT IDENTITY(1, 1) NOT NULL
            CONSTRAINT PK_AcademicAttendanceRecords PRIMARY KEY,
        SessionId BIGINT NOT NULL,
        StudentCode NVARCHAR(30) NOT NULL,
        Status NVARCHAR(16) NOT NULL,
        Note NVARCHAR(300) NULL,
        RecordedAt DATETIME2(0) NOT NULL,
        RecordedByAccountId BIGINT NOT NULL,
        CONSTRAINT FK_AttendanceRecords_Session FOREIGN KEY (SessionId)
            REFERENCES dbo.AcademicSessions (SessionId),
        CONSTRAINT FK_AttendanceRecords_Student FOREIGN KEY (StudentCode)
            REFERENCES dbo.AcademicStudents (StudentCode),
        CONSTRAINT FK_AttendanceRecords_Account FOREIGN KEY (RecordedByAccountId)
            REFERENCES dbo.Accounts (AccountId),
        CONSTRAINT UQ_AttendanceRecords_SessionStudent UNIQUE (SessionId, StudentCode)
    );
END;

GO
IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.AcademicAttendanceRecords')
      AND name = N'CK_AttendanceRecords_Status'
)
    ALTER TABLE dbo.AcademicAttendanceRecords DROP CONSTRAINT CK_AttendanceRecords_Status;

GO
UPDATE dbo.AcademicAttendanceRecords
SET Status = CASE WHEN Status = N'LATE' THEN N'PRESENT' ELSE N'ABSENT' END
WHERE Status NOT IN (N'PRESENT', N'ABSENT');

GO
ALTER TABLE dbo.AcademicAttendanceRecords WITH CHECK
ADD CONSTRAINT CK_AttendanceRecords_Status CHECK (
    Status IN (N'PRESENT', N'ABSENT')
);

GO
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE name = N'IX_AttendanceRecords_Student'
      AND object_id = OBJECT_ID(N'dbo.AcademicAttendanceRecords')
)
    CREATE INDEX IX_AttendanceRecords_Student
        ON dbo.AcademicAttendanceRecords (StudentCode, SessionId);

GO
