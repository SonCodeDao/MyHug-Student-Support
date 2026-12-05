-- Add department-scoped application approval and school-issued result documents.
USE [MyHug];


GO IF COL_LENGTH('dbo.Accounts', 'Department') IS NULL
ALTER TABLE dbo.Accounts
ADD Department NVARCHAR(100) NULL;


DECLARE @roleConstraint sysname;


DECLARE @dropRoleConstraint nvarchar(max);


SELECT
    TOP (1) @roleConstraint = name
FROM
    sys.check_constraints
WHERE
    parent_object_id = OBJECT_ID(N'dbo.Accounts')
    AND definition LIKE N'%SUPERVISOR%'
    AND definition LIKE N'%STUDENT%';


IF @roleConstraint IS NOT NULL BEGIN
SET
    @dropRoleConstraint = N'ALTER TABLE dbo.Accounts DROP CONSTRAINT ' + QUOTENAME(@roleConstraint);


EXEC sys.sp_executesql @dropRoleConstraint;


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
        N'SUPERVISOR',
        N'DEPARTMENT_MANAGER',
        N'ADMIN'
    )
);


IF COL_LENGTH('dbo.ApplicationAttachments', 'AttachmentType') IS NULL
ALTER TABLE dbo.ApplicationAttachments
ADD AttachmentType NVARCHAR(20) NOT NULL CONSTRAINT DF_ApplicationAttachments_Type DEFAULT (N'STUDENT');


GO
UPDATE dbo.Accounts
SET
    Department = N'Phòng đào tạo'
WHERE
    Username = N'demo.staff'
    AND Department IS NULL;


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


GO
