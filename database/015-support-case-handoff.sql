USE [MyHug];
GO

SET XACT_ABORT ON;
BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.SupportCases', N'PendingAssigneeId') IS NULL
    ALTER TABLE dbo.SupportCases ADD PendingAssigneeId BIGINT NULL;

IF COL_LENGTH(N'dbo.SupportCases', N'HandoffDueAt') IS NULL
    ALTER TABLE dbo.SupportCases ADD HandoffDueAt DATETIME2(0) NULL;

IF OBJECT_ID(N'dbo.FK_SupportCases_PendingAssignee', N'F') IS NULL
    EXEC(N'ALTER TABLE dbo.SupportCases ADD CONSTRAINT FK_SupportCases_PendingAssignee
        FOREIGN KEY (PendingAssigneeId) REFERENCES dbo.Accounts (AccountId);');

IF OBJECT_ID(N'dbo.CK_SupportCases_Handoff', N'C') IS NULL
    EXEC(N'ALTER TABLE dbo.SupportCases ADD CONSTRAINT CK_SupportCases_Handoff CHECK (
        (PendingAssigneeId IS NULL AND HandoffDueAt IS NULL)
        OR (PendingAssigneeId IS NOT NULL AND HandoffDueAt IS NOT NULL
            AND AssignedAccountId IS NOT NULL AND PendingAssigneeId <> AssignedAccountId
            AND Status IN (N''OPEN'', N''IN_PROGRESS'', N''WAITING_STUDENT''))
    );');

IF OBJECT_ID(N'dbo.CK_SupportCaseEvents_Type', N'C') IS NOT NULL
    ALTER TABLE dbo.SupportCaseEvents DROP CONSTRAINT CK_SupportCaseEvents_Type;

ALTER TABLE dbo.SupportCaseEvents ADD CONSTRAINT CK_SupportCaseEvents_Type CHECK (
    EventType IN (
        N'CREATED', N'ASSIGNED', N'TRANSFERRED', N'STUDENT_REPLIED', N'STAFF_REPLIED',
        N'STATUS_CHANGED', N'REVIEW_APPROVED', N'REVIEW_RETURNED',
        N'HANDOFF_REQUESTED', N'HANDOFF_CANCELLED'
    )
);

COMMIT TRANSACTION;
GO
