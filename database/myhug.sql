-- UTF-8 source. When running with sqlcmd, specify -f 65001 to preserve Vietnamese text.
-- Example: sqlcmd -S localhost -E -C -f 65001 -i database\myhug.sql
/*
MyHug demo database. Safe to rerun: existing tables are retained and
demo rows are inserted only when their natural/demo key is not present.
All names, tickets, cases and content are fictional.
*/
SET
ANSI_NULLS ON;


SET
ANSI_PADDING ON;


SET
ANSI_WARNINGS ON;


SET
ARITHABORT ON;


SET
CONCAT_NULL_YIELDS_NULL ON;


SET
QUOTED_IDENTIFIER ON;


SET
NUMERIC_ROUNDABORT OFF;


GO IF DB_ID(N'MyHug') IS NULL BEGIN
CREATE DATABASE [MyHug];


END;


GO
USE [MyHug];


GO IF OBJECT_ID(N'dbo.Campuses', N'U') IS NULL BEGIN
CREATE TABLE dbo.Campuses (
    CampusId NVARCHAR(20) NOT NULL CONSTRAINT PK_Campuses PRIMARY KEY,
    Name NVARCHAR(100) NOT NULL,
    Address NVARCHAR(255) NOT NULL,
    Active BIT NOT NULL CONSTRAINT DF_Campuses_Active DEFAULT (1),
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Campuses_CreatedAt DEFAULT (SYSUTCDATETIME())
);


END;


GO IF OBJECT_ID(N'dbo.Services', N'U') IS NULL BEGIN
CREATE TABLE dbo.Services (
    ServiceId NVARCHAR(20) NOT NULL CONSTRAINT PK_Services PRIMARY KEY,
    Name NVARCHAR(150) NOT NULL,
    Category NVARCHAR(60) NOT NULL,
    Department NVARCHAR(100) NULL,
    Description NVARCHAR(500) NOT NULL,
    AverageMinutes SMALLINT NOT NULL,
    OnlineAvailable BIT NOT NULL CONSTRAINT DF_Services_Online DEFAULT (1),
    QueueAvailable BIT NOT NULL CONSTRAINT DF_Services_Queue DEFAULT (1),
    Active BIT NOT NULL CONSTRAINT DF_Services_Active DEFAULT (1),
    CONSTRAINT CK_Services_AverageMinutes CHECK (AverageMinutes BETWEEN 1 AND 240)
);


END;


GO IF COL_LENGTH(N'dbo.Services', N'Department') IS NULL
ALTER TABLE dbo.Services
ADD Department NVARCHAR(100) NULL;


GO IF OBJECT_ID(N'dbo.Counters', N'U') IS NULL BEGIN
CREATE TABLE dbo.Counters (
    CounterId NVARCHAR(20) NOT NULL CONSTRAINT PK_Counters PRIMARY KEY,
    CampusId NVARCHAR(20) NOT NULL,
    ServiceId NVARCHAR(20) NOT NULL,
    Name NVARCHAR(80) NOT NULL,
    IsOpen BIT NOT NULL CONSTRAINT DF_Counters_IsOpen DEFAULT (1),
    IsPaused BIT NOT NULL CONSTRAINT DF_Counters_IsPaused DEFAULT (0),
    CONSTRAINT FK_Counters_Campuses FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT FK_Counters_Services FOREIGN KEY (ServiceId) REFERENCES dbo.Services (ServiceId),
    CONSTRAINT UQ_Counters_Campus_Name UNIQUE (CampusId, Name)
);


END;


GO IF OBJECT_ID(N'dbo.Accounts', N'U') IS NULL BEGIN
CREATE TABLE dbo.Accounts (
    AccountId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_Accounts PRIMARY KEY,
    Username NVARCHAR(50) NOT NULL,
    PasswordHash NVARCHAR(100) NOT NULL,
    FullName NVARCHAR(120) NOT NULL,
    Email NVARCHAR(160) NOT NULL,
    Phone NVARCHAR(20) NULL,
    StudentId NVARCHAR(30) NULL,
    BirthYear SMALLINT NULL,
    ROLE NVARCHAR(20) NOT NULL,
    CampusId NVARCHAR(20) NULL,
    Department NVARCHAR(100) NULL,
    Active BIT NOT NULL CONSTRAINT DF_Accounts_Active DEFAULT (1),
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Accounts_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT UQ_Accounts_Username UNIQUE (Username),
    CONSTRAINT UQ_Accounts_Email UNIQUE (Email),
    CONSTRAINT FK_Accounts_Campuses FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT CK_Accounts_Role CHECK (
        ROLE IN (
            N'STUDENT',
            N'STAFF',
            N'LECTURER',
            N'SUPERVISOR',
            N'DEPARTMENT_MANAGER',
            N'ADMIN'
        )
    ),
    CONSTRAINT CK_Accounts_BirthYear CHECK (
        BirthYear IS NULL
        OR BirthYear BETWEEN 1900 AND 2100
    )
);


END;


GO IF COL_LENGTH('dbo.Accounts', 'Department') IS NULL
ALTER TABLE dbo.Accounts
ADD Department NVARCHAR(100) NULL;


DECLARE @accountRoleConstraintName sysname;


DECLARE @accountRoleDropSql nvarchar(max);


SELECT
    TOP (1) @accountRoleConstraintName = name
FROM
    sys.check_constraints
WHERE
    parent_object_id = OBJECT_ID(N'dbo.Accounts')
    AND definition LIKE N'%SUPERVISOR%'
    AND definition LIKE N'%STUDENT%';


IF @accountRoleConstraintName IS NOT NULL BEGIN
SET
    @accountRoleDropSql = N'ALTER TABLE dbo.Accounts DROP CONSTRAINT ' + QUOTENAME(@accountRoleConstraintName);


EXEC sys.sp_executesql @accountRoleDropSql;


END;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.check_constraints
    WHERE
        parent_object_id = OBJECT_ID(N'dbo.Accounts')
        AND name = N'CK_Accounts_Role'
)
ALTER TABLE dbo.Accounts
ADD CONSTRAINT CK_Accounts_Role CHECK (
    ROLE IN (
        N'STUDENT',
        N'STAFF',
        N'LECTURER',
        N'SUPERVISOR',
        N'DEPARTMENT_MANAGER',
        N'ADMIN'
    )
);


GO IF OBJECT_ID(N'dbo.WorkShifts', N'U') IS NULL BEGIN
CREATE TABLE dbo.WorkShifts (
    ShiftId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_WorkShifts PRIMARY KEY,
    StaffAccountId BIGINT NOT NULL,
    CampusId NVARCHAR(20) NOT NULL,
    CounterId NVARCHAR(20) NULL,
    StartsAt DATETIME2(0) NOT NULL,
    EndsAt DATETIME2(0) NOT NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_WorkShifts_Status DEFAULT (N'SCHEDULED'),
    Notes NVARCHAR(255) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_WorkShifts_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_WorkShifts_Staff FOREIGN KEY (StaffAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_WorkShifts_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT FK_WorkShifts_Counter FOREIGN KEY (CounterId) REFERENCES dbo.Counters (CounterId),
    CONSTRAINT CK_WorkShifts_Time CHECK (EndsAt > StartsAt),
    CONSTRAINT CK_WorkShifts_Status CHECK (Status IN (N'SCHEDULED', N'CANCELLED'))
);


END;


GO IF OBJECT_ID(N'dbo.KnowledgeArticles', N'U') IS NULL BEGIN
CREATE TABLE dbo.KnowledgeArticles (
    ArticleId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_KnowledgeArticles PRIMARY KEY,
    Slug NVARCHAR(100) NOT NULL,
    Title NVARCHAR(180) NOT NULL,
    Topic NVARCHAR(80) NOT NULL,
    Body NVARCHAR(MAX) NOT NULL,
    SourceLabel NVARCHAR(200) NOT NULL,
    VersionNo INT NOT NULL CONSTRAINT DF_KnowledgeArticles_Version DEFAULT (1),
    EffectiveFrom DATE NOT NULL,
    EffectiveTo DATE NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_KnowledgeArticles_Status DEFAULT (N'PUBLISHED'),
    UpdatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_KnowledgeArticles_UpdatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT UQ_KnowledgeArticles_Slug_Version UNIQUE (Slug, VersionNo),
    CONSTRAINT CK_KnowledgeArticles_Status CHECK (Status IN (N'DRAFT', N'PUBLISHED', N'ARCHIVED')),
    CONSTRAINT CK_KnowledgeArticles_Version CHECK (VersionNo > 0)
);


END;


GO IF OBJECT_ID(N'dbo.SupportCases', N'U') IS NULL BEGIN
CREATE TABLE dbo.SupportCases (
    CaseId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_SupportCases PRIMARY KEY,
    CaseNumber NVARCHAR(24) NOT NULL,
    StudentAccountId BIGINT NOT NULL,
    AssignedAccountId BIGINT NULL,
    PendingAssigneeId BIGINT NULL,
    HandoffDueAt DATETIME2(0) NULL,
    CampusId NVARCHAR(20) NOT NULL,
    ServiceId NVARCHAR(20) NOT NULL,
    Channel NVARCHAR(20) NOT NULL,
    Subject NVARCHAR(180) NOT NULL,
    Summary NVARCHAR(1200) NOT NULL,
    Status NVARCHAR(24) NOT NULL CONSTRAINT DF_SupportCases_Status DEFAULT (N'OPEN'),
    Priority NVARCHAR(16) NOT NULL CONSTRAINT DF_SupportCases_Priority DEFAULT (N'NORMAL'),
    SlaDueAt DATETIME2(0) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_SupportCases_CreatedAt DEFAULT (SYSUTCDATETIME()),
    UpdatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_SupportCases_UpdatedAt DEFAULT (SYSUTCDATETIME()),
    ClosedAt DATETIME2(0) NULL,
    CONSTRAINT UQ_SupportCases_CaseNumber UNIQUE (CaseNumber),
    CONSTRAINT FK_SupportCases_Student FOREIGN KEY (StudentAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_SupportCases_Assignee FOREIGN KEY (AssignedAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_SupportCases_PendingAssignee FOREIGN KEY (PendingAssigneeId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT CK_SupportCases_Handoff CHECK (
        (PendingAssigneeId IS NULL AND HandoffDueAt IS NULL)
        OR (PendingAssigneeId IS NOT NULL AND HandoffDueAt IS NOT NULL
            AND AssignedAccountId IS NOT NULL AND PendingAssigneeId <> AssignedAccountId
            AND Status IN (N'OPEN', N'IN_PROGRESS', N'WAITING_STUDENT'))
    ),
    CONSTRAINT FK_SupportCases_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT FK_SupportCases_Service FOREIGN KEY (ServiceId) REFERENCES dbo.Services (ServiceId),
    CONSTRAINT CK_SupportCases_Channel CHECK (Channel IN (N'AI', N'WEB', N'COUNTER')),
    CONSTRAINT CK_SupportCases_Status CHECK (
        Status IN (
            N'OPEN',
            N'IN_PROGRESS',
            N'WAITING_STUDENT',
            N'APPROVAL_PENDING',
            N'RESOLVED',
            N'CLOSED'
        )
    ),
    CONSTRAINT CK_SupportCases_Priority CHECK (Priority IN (N'LOW', N'NORMAL', N'HIGH'))
);


END;


GO IF OBJECT_ID(N'dbo.SupportCaseEvents', N'U') IS NULL BEGIN
CREATE TABLE dbo.SupportCaseEvents (
    EventId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_SupportCaseEvents PRIMARY KEY,
    CaseId BIGINT NOT NULL,
    ActorAccountId BIGINT NULL,
    EventType NVARCHAR(32) NOT NULL,
    FromStatus NVARCHAR(24) NULL,
    ToStatus NVARCHAR(24) NULL,
    PreviousAssigneeId BIGINT NULL,
    NewAssigneeId BIGINT NULL,
    Note NVARCHAR(600) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_SupportCaseEvents_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_SupportCaseEvents_Case FOREIGN KEY (CaseId) REFERENCES dbo.SupportCases (CaseId) ON DELETE CASCADE,
    CONSTRAINT FK_SupportCaseEvents_Actor FOREIGN KEY (ActorAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_SupportCaseEvents_PreviousAssignee FOREIGN KEY (PreviousAssigneeId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_SupportCaseEvents_NewAssignee FOREIGN KEY (NewAssigneeId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT CK_SupportCaseEvents_Type CHECK (
        EventType IN (
            N'CREATED',
            N'ASSIGNED',
            N'TRANSFERRED',
            N'STUDENT_REPLIED',
            N'STAFF_REPLIED',
            N'STATUS_CHANGED',
            N'REVIEW_APPROVED',
            N'REVIEW_RETURNED',
            N'HANDOFF_REQUESTED',
            N'HANDOFF_CANCELLED'
        )
    )
);


END;


GO IF OBJECT_ID(N'dbo.StudentRestrictions', N'U') IS NULL BEGIN
CREATE TABLE dbo.StudentRestrictions (
    RestrictionId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_StudentRestrictions PRIMARY KEY,
    StudentAccountId BIGINT NOT NULL,
    CreatedByAccountId BIGINT NOT NULL,
    RevokedByAccountId BIGINT NULL,
    Reason NVARCHAR(500) NOT NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_StudentRestrictions_CreatedAt DEFAULT (SYSUTCDATETIME()),
    ExpiresAt DATETIME2(0) NOT NULL,
    RevokedAt DATETIME2(0) NULL,
    CONSTRAINT FK_StudentRestrictions_Student FOREIGN KEY (StudentAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_StudentRestrictions_CreatedBy FOREIGN KEY (CreatedByAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_StudentRestrictions_RevokedBy FOREIGN KEY (RevokedByAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT CK_StudentRestrictions_Reason CHECK (LEN(LTRIM(RTRIM(Reason))) >= 12)
);


CREATE INDEX IX_StudentRestrictions_Student_Expiry ON dbo.StudentRestrictions (StudentAccountId, ExpiresAt, RevokedAt);


END;


GO IF OBJECT_ID(N'dbo.Conversations', N'U') IS NULL BEGIN
CREATE TABLE dbo.Conversations (
    ConversationId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_Conversations PRIMARY KEY,
    StudentAccountId BIGINT NOT NULL,
    CaseId BIGINT NULL,
    Title NVARCHAR(180) NOT NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_Conversations_Status DEFAULT (N'ACTIVE'),
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Conversations_CreatedAt DEFAULT (SYSUTCDATETIME()),
    UpdatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Conversations_UpdatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_Conversations_Student FOREIGN KEY (StudentAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_Conversations_Case FOREIGN KEY (CaseId) REFERENCES dbo.SupportCases (CaseId),
    CONSTRAINT CK_Conversations_Status CHECK (Status IN (N'ACTIVE', N'ESCALATED', N'CLOSED'))
);


END;


GO IF OBJECT_ID(N'dbo.Messages', N'U') IS NULL BEGIN
CREATE TABLE dbo.Messages (
    MessageId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_Messages PRIMARY KEY,
    ConversationId BIGINT NOT NULL,
    SenderRole NVARCHAR(16) NOT NULL,
    Body NVARCHAR(MAX) NOT NULL,
    Provider NVARCHAR(24) NULL,
    SourceArticleIds NVARCHAR(500) NULL,
    ReadAt DATETIME2(0) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Messages_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_Messages_Conversation FOREIGN KEY (ConversationId) REFERENCES dbo.Conversations (ConversationId) ON DELETE CASCADE,
    CONSTRAINT CK_Messages_SenderRole CHECK (
        SenderRole IN (N'STUDENT', N'ASSISTANT', N'STAFF', N'SYSTEM')
    ),
    CONSTRAINT CK_Messages_Provider CHECK (
        Provider IS NULL
        OR Provider IN (N'GEMINI', N'SIMULATED')
    )
);


END;


GO IF OBJECT_ID(N'dbo.MessageAttachments', N'U') IS NULL BEGIN
CREATE TABLE dbo.MessageAttachments (
    AttachmentId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_MessageAttachments PRIMARY KEY,
    MessageId BIGINT NOT NULL,
    FileName NVARCHAR(180) NOT NULL,
    ContentType NVARCHAR(100) NOT NULL,
    SizeBytes BIGINT NOT NULL,
    Content VARBINARY(MAX) NOT NULL,
    UploadedAt DATETIME2(0) NOT NULL CONSTRAINT DF_MessageAttachments_UploadedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_MessageAttachments_Message FOREIGN KEY (MessageId) REFERENCES dbo.Messages (MessageId) ON DELETE CASCADE,
    CONSTRAINT CK_MessageAttachments_Size CHECK (SizeBytes BETWEEN 1 AND 4194304),
    CONSTRAINT CK_MessageAttachments_Type CHECK (
        ContentType IN (
            N'application/pdf',
            N'image/png',
            N'image/jpeg',
            N'text/plain'
        )
    )
);


END;


GO IF OBJECT_ID(N'dbo.QueueTickets', N'U') IS NULL BEGIN
CREATE TABLE dbo.QueueTickets (
    TicketId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_QueueTickets PRIMARY KEY,
    TicketNumber NVARCHAR(24) NOT NULL,
    AccessTokenHash NVARCHAR(64) NULL,
    QueueNumber INT NOT NULL,
    StudentAccountId BIGINT NULL,
    CaseId BIGINT NULL,
    CampusId NVARCHAR(20) NOT NULL,
    ServiceId NVARCHAR(20) NOT NULL,
    CounterId NVARCHAR(20) NULL,
    FullName NVARCHAR(120) NOT NULL,
    StudentId NVARCHAR(30) NOT NULL,
    BirthYear SMALLINT NOT NULL,
    Phone NVARCHAR(20) NOT NULL,
    QueueDate DATE NOT NULL,
    Status NVARCHAR(20) NOT NULL CONSTRAINT DF_QueueTickets_Status DEFAULT (N'WAITING'),
    IssuedAt DATETIME2(0) NOT NULL CONSTRAINT DF_QueueTickets_IssuedAt DEFAULT (SYSUTCDATETIME()),
    CalledAt DATETIME2(0) NULL,
    StartedAt DATETIME2(0) NULL,
    CompletedAt DATETIME2(0) NULL,
    CONSTRAINT UQ_QueueTickets_Number UNIQUE (TicketNumber),
    CONSTRAINT UQ_QueueTickets_Campus_Date_Number UNIQUE (CampusId, QueueDate, QueueNumber),
    CONSTRAINT FK_QueueTickets_Student FOREIGN KEY (StudentAccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_QueueTickets_Case FOREIGN KEY (CaseId) REFERENCES dbo.SupportCases (CaseId),
    CONSTRAINT FK_QueueTickets_Campus FOREIGN KEY (CampusId) REFERENCES dbo.Campuses (CampusId),
    CONSTRAINT FK_QueueTickets_Service FOREIGN KEY (ServiceId) REFERENCES dbo.Services (ServiceId),
    CONSTRAINT FK_QueueTickets_Counter FOREIGN KEY (CounterId) REFERENCES dbo.Counters (CounterId),
    CONSTRAINT CK_QueueTickets_Status CHECK (
        Status IN (
            N'WAITING',
            N'CALLED',
            N'SERVING',
            N'COMPLETED',
            N'SKIPPED',
            N'CANCELLED'
        )
    ),
    CONSTRAINT CK_QueueTickets_Number CHECK (QueueNumber > 0),
    CONSTRAINT CK_QueueTickets_BirthYear CHECK (BirthYear BETWEEN 1900 AND 2100)
);


END;


GO IF COL_LENGTH(N'dbo.QueueTickets', N'AccessTokenHash') IS NULL
ALTER TABLE dbo.QueueTickets
ADD AccessTokenHash NVARCHAR(64) NULL;


GO IF OBJECT_ID(N'dbo.Notifications', N'U') IS NULL BEGIN
CREATE TABLE dbo.Notifications (
    NotificationId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_Notifications PRIMARY KEY,
    AccountId BIGINT NOT NULL,
    Title NVARCHAR(160) NOT NULL,
    Body NVARCHAR(600) NOT NULL,
    ReadAt DATETIME2(0) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Notifications_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_Notifications_Account FOREIGN KEY (AccountId) REFERENCES dbo.Accounts (AccountId) ON DELETE CASCADE
);


END;


GO IF OBJECT_ID(N'dbo.AuditLogs', N'U') IS NULL BEGIN
CREATE TABLE dbo.AuditLogs (
    AuditLogId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_AuditLogs PRIMARY KEY,
    AccountId BIGINT NULL,
    Path NVARCHAR(300) NOT NULL,
    HttpMethod NVARCHAR(10) NOT NULL,
    Action NVARCHAR(100) NOT NULL,
    Result NVARCHAR(16) NOT NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_AuditLogs_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_AuditLogs_Account FOREIGN KEY (AccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT CK_AuditLogs_Result CHECK (Result IN (N'ALLOWED', N'BLOCKED', N'ERROR'))
);


END;


GO IF OBJECT_ID(N'dbo.Feedback', N'U') IS NULL BEGIN
CREATE TABLE dbo.Feedback (
    FeedbackId BIGINT IDENTITY(1, 1) NOT NULL CONSTRAINT PK_Feedback PRIMARY KEY,
    AccountId BIGINT NOT NULL,
    CaseId BIGINT NULL,
    TicketId BIGINT NULL,
    Rating TINYINT NOT NULL,
    Comment NVARCHAR(500) NULL,
    CreatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_Feedback_CreatedAt DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT FK_Feedback_Account FOREIGN KEY (AccountId) REFERENCES dbo.Accounts (AccountId),
    CONSTRAINT FK_Feedback_Case FOREIGN KEY (CaseId) REFERENCES dbo.SupportCases (CaseId),
    CONSTRAINT FK_Feedback_Ticket FOREIGN KEY (TicketId) REFERENCES dbo.QueueTickets (TicketId),
    CONSTRAINT CK_Feedback_Rating CHECK (Rating BETWEEN 1 AND 5)
);


END;


GO IF OBJECT_ID(N'dbo.SystemSettings', N'U') IS NULL BEGIN
CREATE TABLE dbo.SystemSettings (
    SettingKey NVARCHAR(60) NOT NULL CONSTRAINT PK_SystemSettings PRIMARY KEY,
    SettingValue NVARCHAR(500) NOT NULL,
    UpdatedAt DATETIME2(0) NOT NULL CONSTRAINT DF_SystemSettings_UpdatedAt DEFAULT (SYSUTCDATETIME())
);


END;


GO
/* Fictional demo seeds; no personal or institutional data is used. */
IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Campuses
    WHERE
        CampusId = N'cs1'
)
INSERT
    dbo.Campuses (CampusId, Name, Address)
VALUES
    (
        N'cs1',
        N'Campus Central',
        N'Tòa A · 12 Nguyễn Văn Bảo'
    ),
    (
        N'cs2',
        N'Campus Riverside',
        N'Tòa B · Khu đô thị đại học'
    );


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Services
    WHERE
        ServiceId = N'sv1'
)
INSERT
    dbo.Services (
        ServiceId,
        Name,
        Category,
        Department,
        Description,
        AverageMinutes,
        OnlineAvailable,
        QueueAvailable
    )
VALUES
    (
        N'sv1',
        N'Học vụ & xác nhận sinh viên',
        N'Học vụ',
        N'Phòng đào tạo',
        N'Hướng dẫn thủ tục học vụ, giấy xác nhận và thông tin sinh viên.',
        8,
        1,
        1
    ),
    (
        N'sv2',
        N'Học phí & hỗ trợ tài chính',
        N'Tài chính',
        N'Phòng tài chính',
        N'Tra cứu và hướng dẫn các thủ tục học phí, hỗ trợ tài chính.',
        12,
        1,
        1
    ),
    (
        N'sv3',
        N'Tư vấn học tập & nghề nghiệp',
        N'Tư vấn',
        N'Phòng công tác sinh viên',
        N'Hỗ trợ lựa chọn môn học, lộ trình học và định hướng nghề nghiệp.',
        20,
        1,
        1
    );


UPDATE dbo.Services
SET
    Department = CASE
        WHEN Category LIKE N'%Học vụ%'
        OR Category LIKE N'%Đào tạo%' THEN N'Phòng đào tạo'
        WHEN Category LIKE N'%Tài chính%'
        OR Category LIKE N'%Học phí%' THEN N'Phòng tài chính'
        WHEN Category LIKE N'%Tư vấn%'
        OR Category LIKE N'%Sinh viên%' THEN N'Phòng công tác sinh viên'
        ELSE Department
    END
WHERE
    Department IS NULL
    OR Department = N'';


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Counters
    WHERE
        CounterId = N'q1'
)
INSERT
    dbo.Counters (CounterId, CampusId, ServiceId, Name)
VALUES
    (N'q1', N'cs1', N'sv1', N'Quầy 01'),
    (N'q2', N'cs1', N'sv2', N'Quầy 02'),
    (N'q3', N'cs1', N'sv3', N'Quầy 03'),
    (N'q4', N'cs2', N'sv1', N'Quầy 04');


/* PasswordHash is set by the local demo bootstrap so credentials never live in this SQL file. */
IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Accounts
    WHERE
        Username = N'demo.student'
)
INSERT
    dbo.Accounts (
        Username,
        PasswordHash,
        FullName,
        Email,
        Phone,
        StudentId,
        BirthYear,
        ROLE,
        CampusId
    )
VALUES
    (
        N'demo.student',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Nguyễn Minh An',
        N'student@myhug.demo',
        N'0900000001',
        N'SV20260001',
        2004,
        N'STUDENT',
        N'cs1'
    ),
    (
        N'demo.staff',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Trần Hoàng Nam',
        N'staff@myhug.demo',
        N'0900000002',
        NULL,
        NULL,
        N'STAFF',
        N'cs1'
    ),
    (
        N'demo.admin',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Lê Thu Phương',
        N'admin@myhug.demo',
        N'0900000003',
        NULL,
        NULL,
        N'ADMIN',
        N'cs1'
    );


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Accounts
    WHERE
        Username = N'demo.manager'
)
INSERT
    dbo.Accounts (
        Username,
        PasswordHash,
        FullName,
        Email,
        Phone,
        ROLE,
        CampusId,
        Department
    )
VALUES
    (
        N'demo.manager',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Nguyễn Thu Hà',
        N'manager.academic@myhug.demo',
        N'0900000011',
        N'DEPARTMENT_MANAGER',
        N'cs1',
        N'Phòng đào tạo'
    ),
    (
        N'demo.manager-affairs',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Trần Minh Thư',
        N'manager.affairs@myhug.demo',
        N'0900000012',
        N'DEPARTMENT_MANAGER',
        N'cs1',
        N'Phòng công tác sinh viên'
    ),
    (
        N'demo.manager-finance',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Phạm Quốc Bảo',
        N'manager.finance@myhug.demo',
        N'0900000013',
        N'DEPARTMENT_MANAGER',
        N'cs1',
        N'Phòng tài chính'
    ),
    (
        N'demo.manager-exams',
        N'BOOTSTRAP_BCRYPT_HASH',
        N'Lê Hoàng Yến',
        N'manager.exams@myhug.demo',
        N'0900000014',
        N'DEPARTMENT_MANAGER',
        N'cs1',
        N'Phòng khảo thí'
    );


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.KnowledgeArticles
    WHERE
        Slug = N'xac-nhan-sinh-vien'
        AND VersionNo = 1
)
INSERT
    dbo.KnowledgeArticles (
        Slug,
        Title,
        Topic,
        Body,
        SourceLabel,
        EffectiveFrom
    )
VALUES
    (
        N'xac-nhan-sinh-vien',
        N'Xin giấy xác nhận sinh viên',
        N'Học vụ',
        N'Sinh viên chuẩn bị thẻ sinh viên và đơn đề nghị xác nhận. Nộp hồ sơ tại quầy Học vụ hoặc gửi yêu cầu trực tuyến. Thời gian xử lý demo: 1 ngày làm việc.',
        N'Cẩm nang dịch vụ sinh viên · bản mô phỏng',
        '2026-01-01'
    ),
    (
        N'ho-tro-hoc-phi',
        N'Hướng dẫn yêu cầu hỗ trợ học phí',
        N'Tài chính',
        N'Chuẩn bị mã sinh viên, thông tin kỳ học và chứng từ liên quan nếu có. Nhân viên sẽ kiểm tra thông tin trong yêu cầu demo và phản hồi qua cổng hỗ trợ.',
        N'Cẩm nang dịch vụ sinh viên · bản mô phỏng',
        '2026-01-01'
    ),
    (
        N'tu-van-lo-trinh',
        N'Đặt lịch tư vấn lộ trình học tập',
        N'Tư vấn',
        N'Chọn chủ đề cần trao đổi, mô tả mục tiêu học tập và chọn hình thức trực tuyến hoặc tại campus. Thông tin chuyên viên và lịch là dữ liệu mô phỏng.',
        N'Cẩm nang dịch vụ sinh viên · bản mô phỏng',
        '2026-01-01'
    ),
    (
        N'check-in-kiosk',
        N'Lấy số và check-in tại cơ sở',
        N'Hàng chờ',
        N'Chọn đúng campus, dịch vụ và nhập thông tin sinh viên. Đến quầy sau khi màn hình gọi số hiển thị mã lượt của bạn. Mã số và thời gian chờ trong bản demo được mô phỏng.',
        N'Hướng dẫn kiosk MyHug · bản mô phỏng',
        '2026-01-01'
    ),
    (
        N'bao-mat-thong-tin',
        N'Quyền riêng tư trong bản demo',
        N'Tài khoản',
        N'MyHug chỉ dùng dữ liệu giả lập. Không nhập thông tin thật, mật khẩu thật hoặc tài liệu cá nhân vào phiên demo.',
        N'Thông báo demo MyHug',
        '2026-01-01'
    );


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.SystemSettings
    WHERE
        SettingKey = N'queue.maxWaitMinutes'
)
INSERT
    dbo.SystemSettings (SettingKey, SettingValue)
VALUES
    (N'queue.maxWaitMinutes', N'30'),
    (N'queue.overloadThreshold', N'8'),
    (N'ai.mode', N'SIMULATED'),
    (N'demo.banner', N'Dữ liệu mô phỏng');


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.SupportCases
    WHERE
        CaseNumber = N'MH-DEMO-CASE-001'
) BEGIN
INSERT
    dbo.SupportCases (
        CaseNumber,
        StudentAccountId,
        AssignedAccountId,
        CampusId,
        ServiceId,
        Channel,
        Subject,
        Summary,
        Status,
        Priority,
        SlaDueAt,
        CreatedAt,
        UpdatedAt
    )
SELECT
    N'MH-DEMO-CASE-001',
    student.AccountId,
    NULL,
    N'cs1',
    N'sv1',
    N'AI',
    N'Xin giấy xác nhận sinh viên',
    N'Sinh viên cần xác nhận giấy tờ cần chuẩn bị và thời gian xử lý hồ sơ demo.',
    N'OPEN',
    N'NORMAL',
    DATEADD(hour, 8, SYSUTCDATETIME()),
    DATEADD(minute, -28, SYSUTCDATETIME()),
    DATEADD(minute, -28, SYSUTCDATETIME())
FROM
    dbo.Accounts student
WHERE
    student.Username = N'demo.student';


INSERT
    dbo.SupportCases (
        CaseNumber,
        StudentAccountId,
        AssignedAccountId,
        CampusId,
        ServiceId,
        Channel,
        Subject,
        Summary,
        Status,
        Priority,
        SlaDueAt,
        CreatedAt,
        UpdatedAt
    )
SELECT
    N'MH-DEMO-CASE-002',
    student.AccountId,
    staff.AccountId,
    N'cs1',
    N'sv2',
    N'WEB',
    N'Kiểm tra thông tin hỗ trợ học phí',
    N'Dữ liệu demo cần nhân viên xem lại hướng xử lý và phản hồi sinh viên.',
    N'IN_PROGRESS',
    N'NORMAL',
    DATEADD(hour, 7, SYSUTCDATETIME()),
    DATEADD(hour, -2, SYSUTCDATETIME()),
    DATEADD(minute, -15, SYSUTCDATETIME())
FROM
    dbo.Accounts student
    CROSS JOIN dbo.Accounts staff
WHERE
    student.Username = N'demo.student'
    AND staff.Username = N'demo.staff';


END;


INSERT
    dbo.SupportCaseEvents (
        CaseId,
        ActorAccountId,
        EventType,
        ToStatus,
        Note,
        CreatedAt
    )
SELECT
    support.CaseId,
    support.StudentAccountId,
    N'CREATED',
    support.Status,
    N'Yêu cầu đã được tiếp nhận trong dữ liệu mô phỏng.',
    support.CreatedAt
FROM
    dbo.SupportCases support
WHERE
    NOT EXISTS (
        SELECT
            1
        FROM
            dbo.SupportCaseEvents event
        WHERE
            event.CaseId = support.CaseId
            AND event.EventType = N'CREATED'
    );


INSERT
    dbo.SupportCaseEvents (
        CaseId,
        EventType,
        ToStatus,
        NewAssigneeId,
        Note,
        CreatedAt
    )
SELECT
    support.CaseId,
    N'ASSIGNED',
    support.Status,
    support.AssignedAccountId,
    N'Người phụ trách hiện tại đã được gán trong dữ liệu ban đầu.',
    support.UpdatedAt
FROM
    dbo.SupportCases support
WHERE
    support.AssignedAccountId IS NOT NULL
    AND NOT EXISTS (
        SELECT
            1
        FROM
            dbo.SupportCaseEvents event
        WHERE
            event.CaseId = support.CaseId
            AND event.EventType = N'ASSIGNED'
    );


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Conversations
    WHERE
        StudentAccountId = (
            SELECT
                AccountId
            FROM
                dbo.Accounts
            WHERE
                Username = N'demo.student'
        )
) BEGIN DECLARE @DemoConversationId BIGINT;


INSERT
    dbo.Conversations (
        StudentAccountId,
        CaseId,
        Title,
        Status,
        CreatedAt,
        UpdatedAt
    )
SELECT
    student.AccountId,
    support.CaseId,
    N'Xin giấy xác nhận sinh viên',
    N'ESCALATED',
    DATEADD(minute, -30, SYSUTCDATETIME()),
    DATEADD(minute, -28, SYSUTCDATETIME())
FROM
    dbo.Accounts student
    CROSS JOIN dbo.SupportCases support
WHERE
    student.Username = N'demo.student'
    AND support.CaseNumber = N'MH-DEMO-CASE-001';


SET
    @DemoConversationId = SCOPE_IDENTITY();


INSERT
    dbo.Messages (
        ConversationId,
        SenderRole,
        Body,
        Provider,
        SourceArticleIds,
        CreatedAt
    )
VALUES
    (
        @DemoConversationId,
        N'STUDENT',
        N'Em muốn xin giấy xác nhận sinh viên thì cần chuẩn bị gì?',
        NULL,
        NULL,
        DATEADD(minute, -30, SYSUTCDATETIME())
    ),
    (
        @DemoConversationId,
        N'ASSISTANT',
        N'Theo cẩm nang mô phỏng, bạn chuẩn bị thẻ sinh viên và đơn đề nghị xác nhận. Nếu hồ sơ của bạn có yêu cầu riêng, hãy gửi yêu cầu để nhân viên kiểm tra. Nguồn: Xin giấy xác nhận sinh viên.',
        N'SIMULATED',
        N'1',
        DATEADD(minute, -29, SYSUTCDATETIME())
    );


END;


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.QueueTickets
    WHERE
        CampusId = N'cs1'
        AND QueueDate = CONVERT(date, GETDATE())
) BEGIN
INSERT
    dbo.QueueTickets (
        TicketNumber,
        QueueNumber,
        StudentAccountId,
        CampusId,
        ServiceId,
        CounterId,
        FullName,
        StudentId,
        BirthYear,
        Phone,
        QueueDate,
        Status,
        IssuedAt,
        CalledAt,
        StartedAt
    )
VALUES
    (
        N'MH-cs1-' + CONVERT(char(8), GETDATE(), 112) + N'-001',
        1,
        NULL,
        N'cs1',
        N'sv1',
        N'q1',
        N'Nguyễn Hoàng Hải',
        N'SV20260007',
        2003,
        N'0900000007',
        CONVERT(date, GETDATE()),
        N'SERVING',
        DATEADD(minute, -42, SYSUTCDATETIME()),
        DATEADD(minute, -18, SYSUTCDATETIME()),
        DATEADD(minute, -16, SYSUTCDATETIME())
    ),
    (
        N'MH-cs1-' + CONVERT(char(8), GETDATE(), 112) + N'-002',
        2,
        NULL,
        N'cs1',
        N'sv2',
        N'q2',
        N'Đỗ Ngọc Mai',
        N'SV20260011',
        2002,
        N'0900000011',
        CONVERT(date, GETDATE()),
        N'CALLED',
        DATEADD(minute, -31, SYSUTCDATETIME()),
        DATEADD(minute, -1, SYSUTCDATETIME()),
        NULL
    ),
    (
        N'MH-cs1-' + CONVERT(char(8), GETDATE(), 112) + N'-003',
        3,
        NULL,
        N'cs1',
        N'sv3',
        NULL,
        N'Trần Gia Huy',
        N'SV20260008',
        2004,
        N'0900000008',
        CONVERT(date, GETDATE()),
        N'WAITING',
        DATEADD(minute, -24, SYSUTCDATETIME()),
        NULL,
        NULL
    ),
    (
        N'MH-cs1-' + CONVERT(char(8), GETDATE(), 112) + N'-004',
        4,
        NULL,
        N'cs1',
        N'sv1',
        NULL,
        N'Lê Minh Châu',
        N'SV20260009',
        2005,
        N'0900000009',
        CONVERT(date, GETDATE()),
        N'WAITING',
        DATEADD(minute, -18, SYSUTCDATETIME()),
        NULL,
        NULL
    ),
    (
        N'MH-cs1-' + CONVERT(char(8), GETDATE(), 112) + N'-005',
        5,
        NULL,
        N'cs1',
        N'sv2',
        NULL,
        N'Vũ Anh Tuấn',
        N'SV20260010',
        2006,
        N'0900000010',
        CONVERT(date, GETDATE()),
        N'WAITING',
        DATEADD(minute, -12, SYSUTCDATETIME()),
        NULL,
        NULL
    );


END;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_SupportCases_Status_UpdatedAt'
        AND object_id = OBJECT_ID(N'dbo.SupportCases')
)
CREATE INDEX IX_SupportCases_Status_UpdatedAt ON dbo.SupportCases (Status, UpdatedAt DESC);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_SupportCaseEvents_Case_CreatedAt'
        AND object_id = OBJECT_ID(N'dbo.SupportCaseEvents')
)
CREATE INDEX IX_SupportCaseEvents_Case_CreatedAt ON dbo.SupportCaseEvents (CaseId, CreatedAt, EventId);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_QueueTickets_Campus_Date_Status'
        AND object_id = OBJECT_ID(N'dbo.QueueTickets')
)
CREATE INDEX IX_QueueTickets_Campus_Date_Status ON dbo.QueueTickets (CampusId, QueueDate, Status, QueueNumber);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_WorkShifts_Staff_Start_Status'
        AND object_id = OBJECT_ID(N'dbo.WorkShifts')
)
CREATE INDEX IX_WorkShifts_Staff_Start_Status ON dbo.WorkShifts (StaffAccountId, StartsAt, Status);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_WorkShifts_Counter_Start_Status'
        AND object_id = OBJECT_ID(N'dbo.WorkShifts')
)
CREATE INDEX IX_WorkShifts_Counter_Start_Status ON dbo.WorkShifts (CounterId, StartsAt, Status);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'UX_QueueTickets_AccessTokenHash'
        AND object_id = OBJECT_ID(N'dbo.QueueTickets')
)
CREATE UNIQUE INDEX UX_QueueTickets_AccessTokenHash ON dbo.QueueTickets (AccessTokenHash)
WHERE
    AccessTokenHash IS NOT NULL;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_Messages_Conversation_CreatedAt'
        AND object_id = OBJECT_ID(N'dbo.Messages')
)
CREATE INDEX IX_Messages_Conversation_CreatedAt ON dbo.Messages (ConversationId, CreatedAt);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_AuditLogs_CreatedAt'
        AND object_id = OBJECT_ID(N'dbo.AuditLogs')
)
CREATE INDEX IX_AuditLogs_CreatedAt ON dbo.AuditLogs (CreatedAt DESC);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'UX_Feedback_Case_Account'
        AND object_id = OBJECT_ID(N'dbo.Feedback')
)
CREATE UNIQUE INDEX UX_Feedback_Case_Account ON dbo.Feedback (AccountId, CaseId)
WHERE
    CaseId IS NOT NULL;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_Conversations_Case_UpdatedAt'
        AND object_id = OBJECT_ID(N'dbo.Conversations')
)
CREATE INDEX IX_Conversations_Case_UpdatedAt ON dbo.Conversations (CaseId, UpdatedAt DESC);


GO
SELECT
    N'MyHug schema ready' AS Result,
    DB_NAME() AS DatabaseName;


GO
GO IF OBJECT_ID(N'dbo.ProcedureDefinitions', N'U') IS NULL
CREATE TABLE dbo.ProcedureDefinitions (
    ProcedureId NVARCHAR(40) NOT NULL PRIMARY KEY,
    Title NVARCHAR(180) NOT NULL,
    Category NVARCHAR(80) NOT NULL,
    Description NVARCHAR(1200) NOT NULL,
    Requirements NVARCHAR(1200) NOT NULL,
    Department NVARCHAR(100) NOT NULL,
    ProcessingDays INT NOT NULL CHECK (ProcessingDays BETWEEN 1 AND 30),
    Active BIT NOT NULL DEFAULT 1
);


IF OBJECT_ID(N'dbo.StudentApplications', N'U') IS NULL
CREATE TABLE dbo.StudentApplications (
    ApplicationId BIGINT IDENTITY PRIMARY KEY,
    Reference NVARCHAR(40) NOT NULL UNIQUE,
    StudentId BIGINT NOT NULL REFERENCES dbo.Accounts (AccountId),
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    ProcedureId NVARCHAR(40) NOT NULL REFERENCES dbo.ProcedureDefinitions (ProcedureId),
    Purpose NVARCHAR(2000) NOT NULL,
    Details NVARCHAR(2000) NOT NULL,
    Delivery NVARCHAR(20) NOT NULL,
    Status NVARCHAR(24) NOT NULL CHECK (
        Status IN (
            'DRAFT',
            'SUBMITTED',
            'REVIEWING',
            'NEEDS_INFO',
            'APPROVAL_PENDING',
            'APPROVED',
            'REJECTED',
            'CANCELLED'
        )
    ),
    AssigneeId BIGINT NULL REFERENCES dbo.Accounts (AccountId),
    ResultNote NVARCHAR(2000) NULL,
    AssignedAt DATETIME2 NULL,
    DecisionById BIGINT NULL REFERENCES dbo.Accounts (AccountId),
    DecisionAt DATETIME2 NULL,
    CreatedAt DATETIME2 NOT NULL,
    UpdatedAt DATETIME2 NOT NULL,
    SubmittedAt DATETIME2 NULL,
    DueAt DATETIME2 NULL,
    Version BIGINT NULL
);


IF OBJECT_ID(N'dbo.ApplicationAttachments', N'U') IS NULL
CREATE TABLE dbo.ApplicationAttachments (
    AttachmentId BIGINT IDENTITY PRIMARY KEY,
    ApplicationId BIGINT NOT NULL REFERENCES dbo.StudentApplications (ApplicationId),
    Filename NVARCHAR(180) NOT NULL,
    ContentType NVARCHAR(80) NOT NULL,
    Content VARBINARY(MAX) NOT NULL,
    UploadedAt DATETIME2 NOT NULL,
    AttachmentType NVARCHAR(20) NOT NULL CONSTRAINT DF_ApplicationAttachments_Type DEFAULT (N'STUDENT')
);


IF COL_LENGTH('dbo.ApplicationAttachments', 'AttachmentType') IS NULL
ALTER TABLE dbo.ApplicationAttachments
ADD AttachmentType NVARCHAR(20) NOT NULL CONSTRAINT DF_ApplicationAttachments_Type DEFAULT (N'STUDENT');


IF OBJECT_ID(N'dbo.ApplicationEvents', N'U') IS NULL
CREATE TABLE dbo.ApplicationEvents (
    EventId BIGINT IDENTITY PRIMARY KEY,
    ApplicationId BIGINT NOT NULL REFERENCES dbo.StudentApplications (ApplicationId),
    ActorId BIGINT NOT NULL REFERENCES dbo.Accounts (AccountId),
    ActorName NVARCHAR(120) NOT NULL,
    Action NVARCHAR(40) NOT NULL,
    Note NVARCHAR(2000) NOT NULL,
    Internal BIT NOT NULL DEFAULT 0,
    CreatedAt DATETIME2 NOT NULL
);


IF OBJECT_ID(N'dbo.AppointmentSlots', N'U') IS NULL
CREATE TABLE dbo.AppointmentSlots (
    SlotId BIGINT IDENTITY PRIMARY KEY,
    StaffId BIGINT NOT NULL REFERENCES dbo.Accounts (AccountId),
    CampusId NVARCHAR(20) NOT NULL REFERENCES dbo.Campuses (CampusId),
    AdvisorName NVARCHAR(120) NOT NULL,
    Topic NVARCHAR(120) NOT NULL,
    Location NVARCHAR(180) NOT NULL,
    StartsAt DATETIME2 NOT NULL,
    EndsAt DATETIME2 NOT NULL,
    Active BIT NOT NULL DEFAULT 1,
    CONSTRAINT CK_Slot_Duration CHECK (EndsAt > StartsAt),
    CONSTRAINT UQ_Slot_StaffTime UNIQUE (StaffId, StartsAt)
);


IF OBJECT_ID(N'dbo.StudentAppointments', N'U') IS NULL
CREATE TABLE dbo.StudentAppointments (
    AppointmentId BIGINT IDENTITY PRIMARY KEY,
    StudentId BIGINT NOT NULL REFERENCES dbo.Accounts (AccountId),
    SlotId BIGINT NOT NULL REFERENCES dbo.AppointmentSlots (SlotId),
    Topic NVARCHAR(180) NOT NULL,
    Note NVARCHAR(1200) NOT NULL,
    Mode NVARCHAR(20) NOT NULL,
    Status NVARCHAR(24) NOT NULL,
    Outcome NVARCHAR(1200) NULL,
    CreatedAt DATETIME2 NOT NULL,
    Version BIGINT NULL
);


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = 'UX_Appointment_ActiveSlot'
)
CREATE UNIQUE INDEX UX_Appointment_ActiveSlot ON dbo.StudentAppointments (SlotId)
WHERE
    Status = 'BOOKED';


GO
GO IF COL_LENGTH('dbo.ProcedureDefinitions', 'FieldsSpec') IS NULL
ALTER TABLE dbo.ProcedureDefinitions
ADD FieldsSpec NVARCHAR(2000) NULL;


IF COL_LENGTH('dbo.StudentApplications', 'FormData') IS NULL
ALTER TABLE dbo.StudentApplications
ADD FormData NVARCHAR(4000) NULL;


IF COL_LENGTH(N'dbo.StudentApplications', N'PendingAssigneeId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD PendingAssigneeId BIGINT NULL;
GO

IF COL_LENGTH(N'dbo.StudentApplications', N'InformationRequestedAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD InformationRequestedAt DATETIME2 NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CounterIntake') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CounterIntake BIT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'DecisionRequested') IS NULL
    ALTER TABLE dbo.StudentApplications ADD DecisionRequested BIT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'DeliveredAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD DeliveredAt DATETIME2 NULL;
GO

IF COL_LENGTH(N'dbo.StudentApplications', N'HandoffDueAt') IS NULL
    ALTER TABLE dbo.StudentApplications ADD HandoffDueAt DATETIME2 NULL;
GO

IF COL_LENGTH(N'dbo.StudentApplications', N'RoutingDepartment') IS NULL
    ALTER TABLE dbo.StudentApplications ADD RoutingDepartment NVARCHAR(120) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'PendingDepartment') IS NULL
    ALTER TABLE dbo.StudentApplications ADD PendingDepartment NVARCHAR(120) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'ReviewerOverrideId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD ReviewerOverrideId BIGINT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'RecusedReviewerId') IS NULL
    ALTER TABLE dbo.StudentApplications ADD RecusedReviewerId BIGINT NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CorrectionReason') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CorrectionReason NVARCHAR(1000) NULL;
GO
IF COL_LENGTH(N'dbo.StudentApplications', N'CorrectionVersion') IS NULL
    ALTER TABLE dbo.StudentApplications ADD CorrectionVersion INT NULL;
GO

IF COL_LENGTH('dbo.StudentApplications', 'AssignedAt') IS NULL
ALTER TABLE dbo.StudentApplications
ADD AssignedAt DATETIME2 NULL;


IF COL_LENGTH('dbo.StudentApplications', 'DecisionById') IS NULL
ALTER TABLE dbo.StudentApplications
ADD DecisionById BIGINT NULL REFERENCES dbo.Accounts (AccountId);


IF COL_LENGTH('dbo.StudentApplications', 'DecisionAt') IS NULL
ALTER TABLE dbo.StudentApplications
ADD DecisionAt DATETIME2 NULL;


DECLARE @statusConstraint sysname;


DECLARE @statusDropSql nvarchar(max);


SELECT
    TOP (1) @statusConstraint = name
FROM
    sys.check_constraints
WHERE
    parent_object_id = OBJECT_ID(N'dbo.StudentApplications')
    AND definition LIKE N'%APPROVED%'
    AND definition LIKE N'%SUBMITTED%';


IF @statusConstraint IS NOT NULL BEGIN
SET
    @statusDropSql = N'ALTER TABLE dbo.StudentApplications DROP CONSTRAINT ' + QUOTENAME(@statusConstraint);


EXEC sys.sp_executesql @statusDropSql;


END;


IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.check_constraints
    WHERE
        parent_object_id = OBJECT_ID(N'dbo.StudentApplications')
        AND name = N'CK_StudentApplications_Status'
)
ALTER TABLE dbo.StudentApplications
ADD CONSTRAINT CK_StudentApplications_Status CHECK (
    Status IN (
        'DRAFT',
        'SUBMITTED',
        'REVIEWING',
        'NEEDS_INFO',
        'APPROVAL_PENDING',
        'APPROVED',
        'REJECTED',
        'CANCELLED'
    )
);


GO
GO IF COL_LENGTH('dbo.Notifications', 'ActionUrl') IS NULL
ALTER TABLE dbo.Notifications
ADD ActionUrl NVARCHAR(300) NULL;


GO
