-- Student home actions, department-scoped support review, and case activity history.
USE [MyHug];


GO IF COL_LENGTH(N'dbo.Services', N'Department') IS NULL
ALTER TABLE dbo.Services
ADD Department NVARCHAR(100) NULL;


GO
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


GO IF EXISTS (
    SELECT
        1
    FROM
        sys.check_constraints
    WHERE
        parent_object_id = OBJECT_ID(N'dbo.SupportCases')
        AND name = N'CK_SupportCases_Status'
)
ALTER TABLE dbo.SupportCases DROP CONSTRAINT CK_SupportCases_Status;


ALTER TABLE dbo.SupportCases
ADD CONSTRAINT CK_SupportCases_Status CHECK (
    Status IN (
        N'OPEN',
        N'IN_PROGRESS',
        N'WAITING_STUDENT',
        N'APPROVAL_PENDING',
        N'RESOLVED',
        N'CLOSED'
    )
);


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
            N'REVIEW_RETURNED'
        )
    )
);


END;


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        sys.indexes
    WHERE
        name = N'IX_SupportCaseEvents_Case_CreatedAt'
        AND object_id = OBJECT_ID(N'dbo.SupportCaseEvents')
)
CREATE INDEX IX_SupportCaseEvents_Case_CreatedAt ON dbo.SupportCaseEvents (CaseId, CreatedAt, EventId);


GO IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.SupportCases
    WHERE
        CaseNumber = N'MH-DEMO-CASE-003'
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
    N'MH-DEMO-CASE-003',
    student.AccountId,
    staff.AccountId,
    N'cs1',
    N'sv2',
    N'WEB',
    N'Rà soát đề nghị gia hạn học phí',
    N'Nhân viên đã kiểm tra thông tin mô phỏng và gửi kết quả đề xuất để quản lý phòng tài chính xem xét.',
    N'APPROVAL_PENDING',
    N'NORMAL',
    DATEADD(hour, 6, SYSUTCDATETIME()),
    DATEADD(hour, -1, SYSUTCDATETIME()),
    DATEADD(minute, -10, SYSUTCDATETIME())
FROM
    dbo.Accounts student
    CROSS JOIN dbo.Accounts staff
WHERE
    student.Username = N'demo.student'
    AND staff.Username = N'demo.staff.finance';


END;


IF NOT EXISTS (
    SELECT
        1
    FROM
        dbo.Conversations conversation
        JOIN dbo.SupportCases support ON support.CaseId = conversation.CaseId
    WHERE
        support.CaseNumber = N'MH-DEMO-CASE-003'
) BEGIN DECLARE @ReviewConversationId BIGINT;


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
    support.StudentAccountId,
    support.CaseId,
    support.CaseNumber + N' · ' + support.Subject,
    N'ESCALATED',
    support.CreatedAt,
    support.UpdatedAt
FROM
    dbo.SupportCases support
WHERE
    support.CaseNumber = N'MH-DEMO-CASE-003';


SET
    @ReviewConversationId = SCOPE_IDENTITY();


INSERT
    dbo.Messages (ConversationId, SenderRole, Body, CreatedAt)
VALUES
    (
        @ReviewConversationId,
        N'STAFF',
        N'Đã kiểm tra đề nghị gia hạn học phí theo thông tin mô phỏng. Đề xuất chấp thuận gia hạn đến cuối kỳ. Kết quả đang chờ quản lý Phòng tài chính duyệt.',
        DATEADD(minute, -10, SYSUTCDATETIME())
    );


END;


GO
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


INSERT
    dbo.SupportCaseEvents (
        CaseId,
        ActorAccountId,
        EventType,
        FromStatus,
        ToStatus,
        Note,
        CreatedAt
    )
SELECT
    support.CaseId,
    support.AssignedAccountId,
    N'STATUS_CHANGED',
    N'IN_PROGRESS',
    N'APPROVAL_PENDING',
    N'Nhân viên đã gửi kết quả để quản lý phòng tài chính xem xét.',
    support.UpdatedAt
FROM
    dbo.SupportCases support
WHERE
    support.CaseNumber = N'MH-DEMO-CASE-003'
    AND NOT EXISTS (
        SELECT
            1
        FROM
            dbo.SupportCaseEvents event
        WHERE
            event.CaseId = support.CaseId
            AND event.ToStatus = N'APPROVAL_PENDING'
    );


GO
