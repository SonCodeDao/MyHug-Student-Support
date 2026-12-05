-- MyHug application assignment and independent approval workflow.
-- Run against the MyHug database with sqlcmd, after the base schema.
USE [MyHug];


GO IF COL_LENGTH('dbo.StudentApplications', 'AssignedAt') IS NULL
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
